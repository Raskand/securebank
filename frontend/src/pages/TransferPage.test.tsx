import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { TransferSchema, type Transfer } from '../domain/transfer';
import { ApiError } from '../services/http/errors';
import { Tokens } from '../services/tokens';
import type { TransferService } from '../services/transfers/TransferService';
import { IBANS } from '../mocks/data';
import { server } from '../mocks/node';
import { createHttpTestContainer, createTestContainer, renderRoute } from '../test/renderRoute';

const TRY_ACCOUNT_ID = '2f1c6c1e-3a52-4c8e-9a51-1f8d4a7c9b01';

/** Transfer POST'larını kaydeder: kaç istek gitti, hangi Idempotency-Key ile. */
const posts: { key: string | null; body: unknown }[] = [];
server.events.on('request:start', ({ request }) => {
  if (request.method === 'POST' && new URL(request.url).pathname.endsWith('/api/transfers')) {
    void request
      .clone()
      .json()
      .then((body: unknown) => posts.push({ key: request.headers.get('Idempotency-Key'), body }));
  }
});
afterEach(() => {
  posts.length = 0;
  vi.restoreAllMocks(); // spyOn'lar orijinal fonksiyona döner
});

function renderTransfer(path = '/transfer') {
  return renderRoute(path, { container: createHttpTestContainer() });
}

/** 5xx'te uygulama genelinde bir bildirim de çıkar (AppLayout); bu yüzden "bu metni içeren bir alert var mı" diye bakılır. */
async function expectAlert(text: string) {
  await waitFor(() => {
    expect(screen.getAllByRole('alert').some((a) => a.textContent.includes(text))).toBe(true);
  });
}

async function fillForm(toIban: string, amount: string) {
  const user = userEvent.setup();
  await screen.findByRole('form', { name: 'Transfer formu' });
  await user.type(screen.getByLabelText('Alıcı IBAN'), toIban);
  await user.type(screen.getByLabelText('Tutar'), amount);
  await user.click(screen.getByRole('button', { name: 'Devam et' }));
  return user;
}

describe('Para transferi formu (Gün 5)', () => {
  it('bloke hesap listede seçilemez; ?hesap= ile gönderen önceden seçilir', async () => {
    const user = userEvent.setup();
    renderTransfer(`/transfer?hesap=${TRY_ACCOUNT_ID}`);

    const select = await screen.findByRole('combobox', { name: 'Gönderen hesap' });
    expect(select).toHaveTextContent('TRY hesabı');
    await user.click(select);
    const frozen = screen.getByRole('option', { name: /EUR hesabı.*Bloke/ });
    expect(frozen).toHaveAttribute('aria-disabled', 'true');
  });

  it.each([
    ['TR12', '10', 'Geçerli bir TR IBAN gir (TR + 24 hane)'],
    [IBANS.ELIF, '0', "Tutar 0'dan büyük olmalı"],
    [IBANS.ELIF, '12,345', 'Tutarı 1250,50 biçiminde gir (en fazla 2 kuruş hanesi)'],
    // Bakiye 125.430,75: bir kuruş fazlası. BigInt karşılaştırma (number değil)
    [IBANS.ELIF, '125430,76', 'Tutar bakiyeden büyük olamaz'],
    [IBANS.TRY, '10', 'Gönderen ve alıcı hesap aynı olamaz'],
  ])('doğrulama: alıcı %s, tutar %s → "%s"', async (toIban, amount, message) => {
    renderTransfer();
    await fillForm(toIban, amount);

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posts).toHaveLength(0);
  });

  it('bakiyenin tamamı gönderilebilir (sınır değer; limit yükseltilmiş hesap)', async () => {
    // Gün 12'den beri TRY günlük limiti 50.000: bu testin konusu bakiye sınırı, limit kalanı bakiyeden büyük olsun
    server.use(
      http.get('*/api/accounts/:iban/limits', () =>
        HttpResponse.json({
          day: '2026-12-13',
          dailyLimit: { amount: '500000.00', currency: 'TRY' },
          usedToday: { amount: '0.00', currency: 'TRY' },
          remainingToday: { amount: '500000.00', currency: 'TRY' },
        }),
      ),
    );
    renderTransfer();
    await screen.findByTestId('daily-limit');
    await fillForm(IBANS.ELIF, '125.430,75');

    expect(await screen.findByRole('dialog', { name: 'Transferi onayla' })).toBeInTheDocument();
  });

  it('Gün 12: günlük limiti aşan tutar onaya gitmeden alanda reddedilir; kalan limit gösterilir', async () => {
    renderTransfer();
    expect(await screen.findByTestId('daily-limit')).toHaveTextContent('Kalan:');
    await fillForm(IBANS.ELIF, '50.000,01');

    expect(
      await screen.findByText(/Günlük limitini aşıyor\. Bugün kalan: ₺50\.000,00/),
    ).toBeVisible();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posts).toHaveLength(0);
  });

  it('Gün 12: backend DAILY_LIMIT_EXCEEDED → mesaj tutar alanında, bantta açıklama', async () => {
    server.use(
      http.post('*/api/transfers', () =>
        HttpResponse.json(
          {
            title: 'İşlenemeyen istek',
            status: 422,
            code: 'DAILY_LIMIT_EXCEEDED',
            detail: 'Günlük transfer limiti aşılıyor: bugün kalan 10.00 TRY',
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '100');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    expect(
      await screen.findByText('Günlük transfer limiti aşılıyor: bugün kalan 10.00 TRY'),
    ).toBeVisible();
    await expectAlert('Günlük transfer limitin bu tutara yetmiyor');
  });

  it('onay özetinden sonra COMPLETED → dekont; istek UUID idempotency key taşır', async () => {
    renderTransfer();
    const user = await fillForm('tr64 0006 2000 0000 0012 3456 78', '250,5');

    const dialog = await screen.findByRole('dialog', { name: 'Transferi onayla' });
    expect(dialog).toHaveTextContent('₺250,50');
    expect(dialog).toHaveTextContent('TR64 **** **** **** **** **** 5678');
    expect(dialog).not.toHaveTextContent(IBANS.ELIF); // özet de maskeli

    await user.click(within(dialog).getByRole('button', { name: 'Onayla' }));

    expect(await screen.findByRole('heading', { name: 'Dekont' })).toBeInTheDocument();
    expect(screen.getByText('Transfer tamamlandı')).toBeInTheDocument();
    expect(posts).toHaveLength(1);
    expect(posts[0]?.key).toMatch(/^[0-9a-f-]{36}$/);
    expect(posts[0]?.body).toMatchObject({ amount: { amount: '250.50', currency: 'TRY' } });
  });

  it('eşik üstü tutar PENDING_OTP → OTP ekranı', async () => {
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '15000');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    expect(
      await screen.findByRole('heading', { name: 'Transfer onayı (OTP)' }),
    ).toBeInTheDocument();
  });

  it('Onayla iki kez hızlıca tıklansa da TEK istek gider; gönderim sürerken düğme kilitli', async () => {
    server.use(
      http.post('*/api/transfers', async () => {
        await delay(150);
        return undefined; // asıl handler'a düş
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    const confirm = within(await screen.findByRole('dialog')).getByRole('button', {
      name: 'Onayla',
    });

    await user.dblClick(confirm);

    expect(await screen.findByRole('button', { name: 'Gönderiliyor…' })).toBeDisabled();
    expect(await screen.findByRole('heading', { name: 'Dekont' })).toBeInTheDocument();
    expect(posts).toHaveLength(1);
  });

  it('iş hatası (409 INSUFFICIENT_BALANCE) ProblemDetail mesajıyla alanda gösterilir', async () => {
    server.use(
      http.post('*/api/transfers', () =>
        HttpResponse.json(
          {
            title: 'Yetersiz bakiye',
            status: 409,
            code: 'INSUFFICIENT_BALANCE',
            detail: 'Bakiye bu işlem için yetersiz',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '100');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent('Bakiye yetersiz');
    expect(screen.getByText('Bakiye bu işlem için yetersiz')).toBeInTheDocument(); // tutar alanı altında
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('Gün 9: Spring doğrulama hatası (400 + errors["amount.amount"]) tutar alanının altında', async () => {
    server.use(
      http.post('*/api/transfers', () =>
        HttpResponse.json(
          {
            title: 'Doğrulama hatası',
            status: 400,
            code: 'VALIDATION_FAILED',
            detail: 'İstekte geçersiz alanlar var.',
            errors: { 'amount.amount': ['en fazla 17 tam, 2 kuruş hanesi olmalı'] },
          },
          { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '100');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    expect(await screen.findByText('en fazla 17 tam, 2 kuruş hanesi olmalı')).toBeInTheDocument();
    expect(screen.getByLabelText('Tutar')).toHaveAccessibleDescription(
      /en fazla 17 tam, 2 kuruş hanesi olmalı/,
    );
    await expectAlert('Formdaki işaretli alanları düzelt.');
  });

  it('Gün 11: 409 CONCURRENT_MODIFICATION → çakışma mesajı; "Tekrar dene" aynı isteği yeniden onaya getirir', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls++;
        if (calls > 1) return undefined; // ikinci deneme asıl handler'a: başarılı
        return HttpResponse.json(
          {
            title: 'Çakışma',
            status: 409,
            code: 'CONCURRENT_MODIFICATION',
            detail: 'Hesap aynı anda başka bir işlemle güncellendi.',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        );
      }),
    );
    const { router } = renderTransfer();
    const user = await fillForm(IBANS.ELIF, '100');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await expectAlert('transfer yapılmadı');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    // Otomatik tekrar yok: kullanıcı karar verir
    expect(calls).toBe(1);

    await user.click(screen.getByRole('button', { name: 'Tekrar dene' }));
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await waitFor(() => {
      expect(router.state.location.pathname).toMatch(/\/receipt$/);
    });
    expect(calls).toBe(2);
  });

  it('429 için anlaşılır mesaj gösterilir', async () => {
    server.use(
      http.post('*/api/transfers', () =>
        HttpResponse.json(
          { title: 'Too Many Requests', status: 429 },
          { status: 429, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '100');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Çok fazla işlem denemesi, lütfen bir dakika bekleyin',
    );
  });

  it('belirsiz sonuç (503) sonrası aynı içerikle tekrar: AYNI anahtar, "Tekrar dene" yerine kontrol uyarısı', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls += 1;
        // İlk deneme sunucu hatası; sonrakiler asıl handler'a düşer
        return calls === 1
          ? HttpResponse.json({ title: 'Geçici hata', status: 503 }, { status: 503 })
          : undefined;
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '20000'); // OTP: bakiye değişmez, ekran OTP'ye gider
    const onayla = async () =>
      user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }));

    await onayla();
    await expectAlert('İşlemin sonucu doğrulanamadı');

    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    await onayla(); // içerik aynı: uyarı yok, düğme "Onayla"
    await screen.findByRole('heading', { name: 'Transfer onayı (OTP)' });

    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).toBe(posts[0]?.key);
  });

  it('belirsiz sonuç sonrası İÇERİK değişse de AYNI anahtar gider ve dialog uyarır (çift transfer olmaz)', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json({ title: 'Geçici hata', status: 503 }, { status: 503 })
          : undefined;
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await expectAlert('İşlemin sonucu doğrulanamadı');

    await user.type(screen.getByLabelText('Açıklama (isteğe bağlı)'), 'not');
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('Önceki transferin sonucu doğrulanamadı');
    await user.click(within(dialog).getByRole('button', { name: 'Yine de gönder' }));

    await screen.findByRole('heading', { name: 'Dekont' });
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).toBe(posts[0]?.key);
  });

  it('belirsiz istek aslında işlendiyse: değişen içerik aynı anahtarla 422 alır, ikinci transfer YAPILMAZ', async () => {
    // Backend'i taklit: ilk istek işlendi ama yanıt yolda kayboldu (504). Aynı anahtar + farklı gövde → 422.
    const seen = new Map<string, string>();
    server.use(
      http.post('*/api/transfers', async ({ request }) => {
        const key = request.headers.get('Idempotency-Key') ?? '';
        const body = JSON.stringify(await request.json());
        const earlier = seen.get(key);
        if (earlier === undefined) {
          seen.set(key, body);
          return HttpResponse.json({ title: 'Gateway Timeout', status: 504 }, { status: 504 });
        }
        return HttpResponse.json(
          {
            title: 'Idempotency key tekrar kullanıldı',
            status: 422,
            code: 'IDEMPOTENCY_KEY_REUSED',
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        );
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await expectAlert('İşlemin sonucu doğrulanamadı');

    await user.clear(screen.getByLabelText('Tutar'));
    await user.type(screen.getByLabelText('Tutar'), '11');
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Yine de gönder' }),
    );

    await expectAlert('Önceki transferin işlendiği anlaşılıyor');
    expect(screen.queryByRole('heading', { name: 'Dekont' })).not.toBeInTheDocument();
    // Değiştirilmiş istek formda kalmaz: kullanıcı onu "düzeltme" sanıp ikinci transferi göndermesin
    expect(screen.getByLabelText('Tutar')).toHaveValue('');
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).toBe(posts[0]?.key);
  });

  it('belirsiz sonuç → sayfadan çık → geri dön: anahtar sessionStorage sayesinde AYNI kalır', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json({ title: 'Gateway Timeout', status: 504 }, { status: 504 })
          : undefined;
      }),
    );
    const first = renderTransfer();
    let user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await expectAlert('İşlemin sonucu doğrulanamadı');

    // Depoda istek değil özet var: IBAN/tutar düz metin saklanmaz (Gün 6 denetimi)
    const stored = sessionStorage.getItem('securebank.transfer.uncertain') ?? '';
    expect(stored).not.toContain(IBANS.ELIF);
    expect(stored).not.toContain('10.00');
    expect((JSON.parse(stored) as { digest: string }).digest).toMatch(/^[0-9a-f]{64}$/);

    // Kullanıcı uyarıya uyup hesap hareketlerine gidiyor (form unmount), sonra transfer sayfasına dönüyor
    first.unmount();
    renderTransfer();
    user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await screen.findByRole('heading', { name: 'Dekont' });
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).toBe(posts[0]?.key);
    // Kesin sonuçtan sonra kayıt temizlenir
    expect(sessionStorage.getItem('securebank.transfer.uncertain')).toBeNull();
  });

  it('kesin iş hatası (409) sonrası aynı içerikle tekrar: YENİ anahtar (önbellekteki 409 a takılmaz)', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json(
              {
                title: 'Yetersiz bakiye',
                status: 409,
                code: 'INSUFFICIENT_BALANCE',
                detail: 'Bakiye yetersiz',
              },
              { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
            )
          : undefined;
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await expectAlert('Bakiye yetersiz');

    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await screen.findByRole('heading', { name: 'Dekont' });
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).not.toBe(posts[0]?.key);
  });
});

/**
 * Gün 6: MOCK ve SPY. Burada ağ yok; TransferService'in kendisi sahte (Mockito'da `@Mock TransferService`).
 */
describe('Transfer formu: vi.fn() mock ve vi.spyOn spy', () => {
  const completed: Transfer = TransferSchema.parse({
    id: '0f6a1c2e-1111-4a10-8b00-000000000001',
    fromIban: IBANS.TRY,
    toIban: IBANS.ELIF,
    amount: { amount: '10.00', currency: 'TRY' },
    status: 'COMPLETED',
    createdAt: '2026-12-08T10:00:00Z',
  });

  /** vi.fn(): hem sahte davranış (stub) hem çağrı kaydı (mock). `mock.calls` ≈ Mockito `verify` + `ArgumentCaptor`. */
  function mockTransferService(create: TransferService['create']) {
    const service = {
      create: vi.fn(create),
      getById: vi.fn(() => Promise.resolve(completed)),
      downloadReceipt: vi.fn(),
      confirm: vi.fn(),
      resendOtp: vi.fn(),
    } satisfies TransferService;
    const container = createTestContainer().createScope().registerValue(Tokens.transfers, service);
    renderRoute('/transfer', { container });
    return service;
  }

  it('çift tıklamada create TEK kez çağrılır (vi.fn mock) ve doğru argümanları alır', async () => {
    const service = mockTransferService(
      () => new Promise((resolve) => setTimeout(() => resolve(completed), 100)),
    );
    const user = await fillForm(IBANS.ELIF, '10');

    await user.dblClick(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await screen.findByRole('heading', { name: 'Dekont' });

    expect(service.create).toHaveBeenCalledTimes(1); // Mockito: verify(service, times(1)).create(...)
    expect(service.create).toHaveBeenCalledWith(
      expect.objectContaining({
        fromIban: IBANS.TRY,
        toIban: IBANS.ELIF,
        amount: { amount: '10.00', currency: 'TRY' },
      }),
      expect.stringMatching(/^[0-9a-f-]{36}$/),
    );
    expect(service.getById).toHaveBeenCalledWith(completed.id, expect.any(AbortSignal));
  });

  it('crypto.randomUUID spy: belirsiz sonuçtan sonra tekrar denemede yeni anahtar ÜRETİLMEZ, gönderilen anahtar onun ürettiği', async () => {
    // spyOn: GERÇEK randomUUID çalışır (Mockito @Spy), ama çağrılar kaydedilir
    const uuid = vi.spyOn(crypto, 'randomUUID');
    let attempt = 0;
    const service = mockTransferService(() => {
      attempt += 1;
      return attempt === 1
        ? Promise.reject(new ApiError(503, { title: 'Geçici hata' }))
        : Promise.resolve(completed);
    });
    const user = await fillForm(IBANS.ELIF, '10');
    const onayla = async () =>
      user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }));

    await onayla();
    await expectAlert('İşlemin sonucu doğrulanamadı'); // 503 = belirsiz sonuç: anahtar korunur
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    await onayla();
    await screen.findByRole('heading', { name: 'Dekont' });

    expect(uuid).toHaveBeenCalledTimes(1);
    const generated = uuid.mock.results[0]?.value as string;
    expect(service.create.mock.calls.map(([, key]) => key)).toEqual([generated, generated]);
  });
});

/**
 * Gün 7 erişilebilirlik kriteri: transfer formu fare kullanmadan tamamlanabilmeli. Tüm adımlar klavye:
 * hesap seçimi (ok tuşları), alanlar arası Tab, form gönderimi Enter, onay dialog'unda Tab + Enter.
 */
describe('Transfer formu: sadece klavye (a11y)', () => {
  it('hesap seç → IBAN → tutar → Enter → onay → Enter: dekont', async () => {
    const user = userEvent.setup();
    renderTransfer();
    const select = await screen.findByRole('combobox', { name: 'Gönderen hesap' });

    // Kullanıcı Tab ile forma gelmiş: ilk alan odakta
    select.focus();
    await user.keyboard('{Enter}'); // listeyi aç
    await user.keyboard('{ArrowDown}{Enter}'); // TRY → USD (bloke EUR atlanır)
    expect(select).toHaveTextContent('USD hesabı');
    expect(screen.getByText(/Kullanılabilir bakiye: \$3\.200,00/)).toBeInTheDocument();

    // Odak seçicide kaldı: tekrar aç, bir yukarı (TRY), seç
    await user.keyboard('{Enter}{ArrowUp}{Enter}');
    expect(select).toHaveTextContent('TRY hesabı');

    await user.tab();
    expect(screen.getByLabelText('Alıcı IBAN')).toHaveFocus();
    await user.keyboard(IBANS.ELIF);
    await user.tab();
    expect(screen.getByLabelText('Tutar')).toHaveFocus();
    await user.keyboard('10{Enter}'); // Enter formu gönderir (örtük gönderim)

    const dialog = await screen.findByRole('dialog', { name: 'Transferi onayla' });
    const onayla = within(dialog).getByRole('button', { name: 'Onayla' });
    for (let i = 0; i < 4 && document.activeElement !== onayla; i++) {
      await user.tab(); // dialog odak tuzağı: Tab dialog dışına çıkmaz
      expect(dialog.contains(document.activeElement)).toBe(true);
    }
    expect(onayla).toHaveFocus();
    await user.keyboard('{Enter}');

    expect(await screen.findByRole('heading', { name: 'Dekont' })).toBeInTheDocument();
    expect(posts).toHaveLength(1);
  });

  it("Escape onay dialog'unu kapatır, istek gitmez", async () => {
    const user = userEvent.setup();
    renderTransfer();
    await fillForm(IBANS.ELIF, '10');
    await screen.findByRole('dialog', { name: 'Transferi onayla' });

    await user.keyboard('{Escape}');

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(posts).toHaveLength(0);
  });
});

describe('Transfer formu: özet hesaplanamazsa (güvensiz bağlam)', () => {
  it('sessizce hiçbir şey olmaz yerine banner gösterilir', async () => {
    // Belirsiz kayıt var → onay öncesi özet hesaplanır; crypto.subtle yoksa/başarısızsa
    sessionStorage.setItem(
      'securebank.transfer.uncertain',
      JSON.stringify({ key: 'onceki-anahtar', digest: 'a'.repeat(64) }),
    );
    vi.spyOn(crypto.subtle, 'digest').mockRejectedValue(new Error('crypto.subtle yok'));
    renderTransfer();
    await fillForm(IBANS.ELIF, '10');

    await expectAlert('Transfer hazırlanamadı');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posts).toHaveLength(0);
  });
});

describe('Transfer formu: belirsiz sonuç + özet hesaplanamıyor (Gün 7 fix)', () => {
  it('anahtar YİNE DE korunur: ikinci gönderim aynı anahtarla gider ve dialog uyarır (fail-closed)', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/transfers', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json({ title: 'Gateway Timeout', status: 504 }, { status: 504 })
          : undefined;
      }),
    );
    // Belirsiz sonuçtan sonra özet hesaplanamıyor (ör. crypto.subtle güvensiz bağlamda reddediyor)
    vi.spyOn(crypto.subtle, 'digest').mockRejectedValue(new Error('crypto.subtle yok'));
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );
    await expectAlert('İşlemin sonucu doğrulanamadı');

    // Kayıt silinmedi: anahtar var, özet yok
    const stored = JSON.parse(
      sessionStorage.getItem('securebank.transfer.uncertain') ?? 'null',
    ) as {
      key: string;
      digest: string | null;
    } | null;
    expect(stored).toMatchObject({ digest: null });
    expect(stored?.key).toMatch(/^[0-9a-f-]{36}$/);

    vi.restoreAllMocks(); // ikinci denemede özet yine hesaplanabilir
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    const dialog = await screen.findByRole('dialog');
    // Özetler karşılaştırılamaz → güvenli taraf: "farklı istek" uyarısı
    expect(dialog).toHaveTextContent('Önceki transferin sonucu doğrulanamadı');
    await user.click(within(dialog).getByRole('button', { name: 'Yine de gönder' }));

    await screen.findByRole('heading', { name: 'Dekont' });
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]?.key).toBe(posts[0]?.key);
    expect(posts[0]?.key).toBe(stored?.key);
  });
});

describe('Gün 17: döviz önizlemesi ve transfer sınırı', () => {
  it('kendi USD hesabıma TRY gönderirken kur ve karşı tutar backend’den gösterilir', async () => {
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.USD);
    await user.type(screen.getByLabelText('Tutar'), '3450');

    const preview = await screen.findByRole('region', { name: 'Döviz önizlemesi' });
    expect(preview).toHaveTextContent('Kendi USD hesabına döviz transferi');
    // 1 ÷ 34,50 = 0,02898551 → 4 haneye biçimlenir; 3.450 × 0,02898551 = 100,000009 → 100,00 $
    expect(await within(preview).findByText(/1 TRY = 0,029 USD/)).toBeInTheDocument();
    expect(await within(preview).findByText(/\$100,00/)).toBeInTheDocument();
  });

  it('başka bankadaki alıcıda döviz önizlemesi yok', async () => {
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.ELIF);
    await user.type(screen.getByLabelText('Tutar'), '100');

    expect(screen.queryByRole('region', { name: 'Döviz önizlemesi' })).not.toBeInTheDocument();
  });

  it('dakikalık sınır aşılınca (11. deneme) 429 mesajı', async () => {
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '1');
    const { db: mockDb } = await import('../mocks/db');
    mockDb.transferAttempts = Array.from({ length: 10 }, () => Date.now());
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await expectAlert('Çok fazla işlem denemesi, lütfen bir dakika bekleyin.');
  });

  it('Gün 17 fix: 429 ve 409 IDEMPOTENCY_IN_PROGRESS sonrası tekrar gönderim AYNI anahtarla gider', async () => {
    let call = 0;
    server.use(
      http.post('*/api/transfers', () => {
        call += 1;
        if (call === 1)
          return HttpResponse.json(
            { status: 429, code: 'TOO_MANY_REQUESTS' },
            { status: 429, headers: { 'Content-Type': 'application/problem+json' } },
          );
        if (call === 2)
          return HttpResponse.json(
            { status: 409, code: 'IDEMPOTENCY_IN_PROGRESS' },
            { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
          );
        return undefined; // asıl handler
      }),
    );
    renderTransfer();
    const user = await fillForm(IBANS.ELIF, '10');
    for (let i = 0; i < 3; i++) {
      await user.click(
        within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
      );
      if (i < 2) {
        await screen.findAllByRole('alert');
        await user.click(screen.getByRole('button', { name: 'Devam et' }));
      }
    }

    await waitFor(() => {
      expect(posts).toHaveLength(3);
    });
    expect(new Set(posts.map((p) => p.key)).size).toBe(1);
  });

  it('Gün 17 fix: döviz transferinde önizlemedeki kur istekte; kur değiştiyse uyarı', async () => {
    server.use(
      http.post(
        '*/api/transfers',
        () =>
          HttpResponse.json(
            { status: 409, code: 'FX_RATE_CHANGED', currentRate: '0.03000000' },
            { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        { once: true },
      ),
    );
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.USD);
    await user.type(screen.getByLabelText('Tutar'), '345');
    await within(await screen.findByRole('region', { name: 'Döviz önizlemesi' })).findByText(
      /\$10,00/,
    );
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Onayla' }),
    );

    await expectAlert('Kur değişti, transfer yapılmadı');
    expect(posts[0]?.body).toMatchObject({ expectedFxRate: '0.02898551' });
  });

  it('Gün 18: onay penceresinde kur ve hesaba geçecek tutar görünür', async () => {
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.USD);
    await user.type(screen.getByLabelText('Tutar'), '345');
    await within(await screen.findByRole('region', { name: 'Döviz önizlemesi' })).findByText(
      /\$10,00/,
    );
    await user.click(screen.getByRole('button', { name: 'Devam et' }));

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('1 TRY = 0,029 USD')).toBeInTheDocument();
    expect(within(dialog).getByText('Hesaba geçecek')).toBeInTheDocument();
    expect(within(dialog).getByText(/\$10,00/)).toBeInTheDocument();
  });

  it('Gün 20: son bilinen (stale) kur uyarıyla gösterilir, transfer gönderilmez', async () => {
    server.use(
      http.get('*/api/fx/quote', ({ request }) => {
        const url = new URL(request.url);
        return HttpResponse.json({
          from: url.searchParams.get('from'),
          to: url.searchParams.get('to'),
          rate: '0.02898551',
          rateDate: '2026-12-18',
          amount: { amount: '345.00', currency: 'TRY' },
          converted: { amount: '10.00', currency: 'USD' },
          stale: true,
        });
      }),
    );
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.USD);
    await user.type(screen.getByLabelText('Tutar'), '345');

    expect(await screen.findByText(/son bilinen kur/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    expect(await screen.findByText(/Güncel kur alınamadı/)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posts).toHaveLength(0);
  });

  it('Gün 18: kur alınamazsa dövizli transfer gönderilmez', async () => {
    server.use(
      http.get('*/api/fx/quote', () =>
        HttpResponse.json(
          { status: 503, code: 'FX_RATE_UNAVAILABLE' },
          { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderTransfer();
    const user = userEvent.setup();
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.USD);
    await user.type(screen.getByLabelText('Tutar'), '345');
    await user.click(screen.getByRole('button', { name: 'Devam et' }));

    expect(await screen.findByText(/Güncel kur alınamadı/)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posts).toHaveLength(0);
  });
});
