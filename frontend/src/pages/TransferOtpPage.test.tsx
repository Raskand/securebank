import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { IBANS } from '../mocks/data';
import { db } from '../mocks/db';
import { lastOtpCode } from '../mocks/handlers';
import { server } from '../mocks/node';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/**
 * Gün 17: OTP onay ekranı (RTL + MSW). Akış gerçek: formdan 15.000 TL (eşik 10.000 üstü) → 202 PENDING_OTP → bu ekran.
 * Kod sahte backend'den okunur (backend'de SMS simülasyonu log'a yazar).
 */
async function startPendingTransfer() {
  const user = userEvent.setup();
  const { router } = renderRoute('/transfer', { container: createHttpTestContainer() });
  await screen.findByRole('form', { name: 'Transfer formu' });
  await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.ELIF);
  await user.type(screen.getByLabelText('Tutar'), '15000');
  await user.click(screen.getByRole('button', { name: 'Devam et' }));
  await user.click(
    within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
  );
  await screen.findByRole('heading', { name: 'Transfer onayı (OTP)' });
  const id = /\/transfer\/([^/]+)\/otp/.exec(router.state.location.pathname)?.[1] ?? '';
  return { user, router, id, code: lastOtpCode(id) ?? '' };
}

const boxes = () => screen.getAllByRole('textbox', { name: /Kod hanesi/ });
const firstBox = () => screen.getByRole('textbox', { name: 'Kod hanesi 1/6' });

function wrong(code: string) {
  return code === '000000' ? '111111' : '000000';
}

describe('OTP onay ekranı (Gün 17)', () => {
  it('altı kutu: yazınca odak ilerler, Backspace geri döner; kod tamamlanmadan Onayla kapalı', async () => {
    const { user } = await startPendingTransfer();

    const inputs = boxes();
    expect(inputs).toHaveLength(6);
    expect(
      within(screen.getByRole('group', { name: 'Onay kodu' })).getAllByRole('textbox'),
    ).toHaveLength(6);
    expect(inputs[0]).toHaveAttribute('autocomplete', 'one-time-code');
    expect(screen.getByRole('button', { name: 'Onayla' })).toBeDisabled();

    await user.click(firstBox());
    await user.keyboard('12');
    expect(inputs[0]).toHaveValue('1');
    expect(inputs[1]).toHaveValue('2');
    expect(inputs[2]).toHaveFocus();
    await user.keyboard('{Backspace}');
    expect(inputs[1]).toHaveFocus();
  });

  it('yapıştırma kutulara dağılır, kalan süre ve hak görünür; doğru kodla dekonta gider', async () => {
    const { user, router, id, code } = await startPendingTransfer();
    expect(screen.getByRole('timer', { name: 'Kalan süre' })).toHaveTextContent(
      /Kalan süre (3:00|2:5\d)/,
    );
    expect(screen.getByText('Kalan deneme hakkı: 3')).toBeInTheDocument();

    await user.click(firstBox());
    await user.paste(`${code.slice(0, 3)} ${code.slice(3)}`); // "123 456" gibi
    expect(
      boxes()
        .map((b) => (b as HTMLInputElement).value)
        .join(''),
    ).toBe(code);

    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe(`/transfer/${id}/receipt`);
    });
    expect(db.transfers.get(id)?.status).toBe('COMPLETED');
  });

  it('hatalı kod: kalan hak azalır, kutular temizlenir; 3. hatada iptal ve transfer formuna dönüş', async () => {
    const { user, router, id, code } = await startPendingTransfer();
    const bad = wrong(code);

    for (const left of [2, 1]) {
      await user.click(firstBox());
      await user.paste(bad);
      await user.click(screen.getByRole('button', { name: 'Onayla' }));
      expect(
        await screen.findByText(`Kod hatalı. Kalan deneme hakkın: ${String(left)}.`),
      ).toBeInTheDocument();
      expect(screen.getByText(`Kalan deneme hakkı: ${String(left)}`)).toBeInTheDocument();
      expect(boxes()[0]).toHaveValue('');
    }

    await user.click(firstBox());
    await user.paste(bad);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/transfer');
    });
    expect(
      await screen.findByText(/3 kez hatalı kod girildiği için transfer iptal edildi/),
    ).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Transfer formu' })).toBeInTheDocument();
    expect(db.transfers.get(id)?.status).toBe('CANCELLED');
  });

  it('süre dolunca giriş kapanır, "Tekrar başlat" yeni kod ister ve geri sayım baştan başlar', async () => {
    const { user, id } = await startPendingTransfer();
    // Süresi dolmuş gibi: sunucu kalan süreyi 0 bildirir (ekran yeniden açıldı)
    server.use(
      http.get(
        '*/api/transfers/:id',
        () =>
          HttpResponse.json({
            ...db.transfers.get(id),
            otpExpiresInSeconds: 0,
            otpRemainingAttempts: 3,
          }),
        { once: true },
      ),
    );
    await user.click(screen.getByRole('link', { name: /Vazgeç/ })); // sayfadan çık
    await screen.findByRole('form', { name: 'Transfer formu' });
    renderRoute(`/transfer/${id}/otp`, { container: createHttpTestContainer() });

    expect(await screen.findByText('Süre doldu')).toBeInTheDocument();
    expect(boxes()[0]).toBeDisabled();
    const oldCode = lastOtpCode(id);

    await user.click(screen.getByRole('button', { name: 'Tekrar başlat' }));

    expect(await screen.findByRole('button', { name: 'Onayla' })).toBeInTheDocument();
    expect(screen.getByRole('timer', { name: 'Kalan süre' })).toHaveTextContent(
      /Kalan süre (3:00|2:5\d)/,
    );
    expect(lastOtpCode(id)).toMatch(/^\d{6}$/);
    expect(db.otp.get(id)?.sends).toBe(2);
    expect(oldCode).toBeDefined();
  });

  it('sunucu kodun süresinin dolduğunu söylerse (410) yeni kod istenmesi söylenir', async () => {
    const { user, code } = await startPendingTransfer();
    server.use(
      http.post('*/api/transfers/:id/confirm', () =>
        HttpResponse.json(
          { status: 410, code: 'OTP_EXPIRED', detail: 'Onay kodunun süresi doldu.' },
          { status: 410, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    await user.click(firstBox());
    await user.paste(code);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    expect(await screen.findByText('Kodun süresi doldu. Yeni kod iste.')).toBeInTheDocument();
    // Gün 17 fix: sayacı beklemeden yeni kod istenebilir
    expect(screen.getByRole('button', { name: 'Tekrar başlat' })).toBeInTheDocument();
  });

  it('Gün 17 fix: onay isteği ağ hatası alırsa "kod kullanılmadı" denmez; durum sorulur, tamamlandıysa dekonta gider', async () => {
    const { user, router, id, code } = await startPendingTransfer();
    server.use(
      http.post(
        '*/api/transfers/:id/confirm',
        () => {
          // Sunucu onayı işledi ama yanıt yolda kayboldu
          const transfer = db.transfers.get(id);
          if (transfer) db.transfers.set(id, { ...transfer, status: 'COMPLETED' });
          return HttpResponse.error();
        },
        { once: true },
      ),
    );
    await user.click(firstBox());
    await user.paste(code);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe(`/transfer/${id}/receipt`);
    });
    expect(screen.queryByText(/Kod kullanılmadı/)).not.toBeInTheDocument();
  });

  it('Gün 17 fix: iptal nedeni backend’den (onay süresi doldu) gösterilir, hep "3 hatalı kod" denmez', async () => {
    const { user, router, code } = await startPendingTransfer();
    server.use(
      http.post('*/api/transfers/:id/confirm', () =>
        HttpResponse.json(
          {
            status: 409,
            code: 'TRANSFER_CANCELLED',
            cancelReason: 'EXPIRED',
            detail:
              'Transferin onay süresi doldu ve transfer iptal edildi. Para hesabınızdan çıkmadı.',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    await user.click(firstBox());
    await user.paste(code);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/transfer');
    });
    expect(await screen.findByText(/onay süresi doldu/)).toBeInTheDocument();
    expect(screen.queryByText(/3 kez hatalı/)).not.toBeInTheDocument();
  });

  it('Gün 18: ağ hatasından sonra transfer hâlâ bekliyorsa uyarı çıkar, kod ekranı kalır', async () => {
    const { user, code } = await startPendingTransfer();
    server.use(
      http.post('*/api/transfers/:id/confirm', () => HttpResponse.error(), { once: true }),
    );
    await user.click(firstBox());
    await user.paste(code);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    expect(await screen.findByText(/hâlâ onay bekliyor görünüyor/)).toBeInTheDocument();
    expect(boxes()).toHaveLength(6);
  });

  it('Gün 18: doğrulama refetch’i de başarısız olursa adım ekrandan kalkmaz, ayrı uyarı çıkar', async () => {
    const { user, code } = await startPendingTransfer();
    server.use(
      http.post('*/api/transfers/:id/confirm', () => HttpResponse.error(), { once: true }),
      http.get('*/api/transfers/:id', () => HttpResponse.error()),
    );
    await user.click(firstBox());
    await user.paste(code);
    await user.click(screen.getByRole('button', { name: 'Onayla' }));

    expect(await screen.findByText(/transfer durumu da alınamadı/)).toBeInTheDocument();
    expect(boxes()).toHaveLength(6);
    expect(screen.getByRole('heading', { name: 'Transfer onayı (OTP)' })).toBeInTheDocument();
  });

  it('Gün 18: açılışta iptal edilmiş transfer nötr metinle forma döner', async () => {
    const { id } = await startPendingTransfer();
    const transfer = db.transfers.get(id);
    if (transfer) db.transfers.set(id, { ...transfer, status: 'CANCELLED' });
    cleanup(); // yeni sayfa açılışı: önbellek boş, transfer sunucudan iptal olarak gelir
    renderRoute(`/transfer/${id}/otp`, { container: createHttpTestContainer() });

    expect(
      await screen.findByText('Bu transfer iptal edilmiş. Hesabından para çıkmadı.'),
    ).toBeInTheDocument();
    expect(screen.queryByText(/3 kez hatalı/)).not.toBeInTheDocument();
  });

  it('ekran açılınca ilk kutu odakta', async () => {
    await startPendingTransfer();
    await waitFor(() => {
      expect(firstBox()).toHaveFocus();
    });
  });
});
