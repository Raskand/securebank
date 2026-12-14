import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { problem } from '../../mocks/handlers';
import { server } from '../../mocks/node';
import { createHttpTestContainer, renderRoute } from '../../test/renderRoute';

/**
 * Gün 8: hesap aç modalı, gerçek HTTP katmanı (FetchHttpClient) + MSW ile uçtan uca.
 * Sözleşme: POST /api/accounts → 201 Account; 400 + errors → alan hatası; diğerleri → Snackbar.
 */
async function openDialog() {
  const user = userEvent.setup();
  const view = renderRoute('/accounts', { container: createHttpTestContainer() });
  await screen.findByRole('button', { name: /Hesap seç/ });
  await user.click(screen.getByRole('button', { name: 'Hesap aç' }));
  const dialog = await screen.findByRole('dialog', { name: 'Yeni hesap aç' });
  return { user, dialog, ...view };
}

describe('OpenAccountDialog', () => {
  it('hesap açılır, liste yenilenir (invalidateQueries), yeni hesap seçilir ve bildirim gösterilir', async () => {
    const { user, dialog, router } = await openDialog();

    await user.click(within(dialog).getByRole('radio', { name: /Euro/ }));
    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));

    expect(await screen.findByText(/EUR hesabın açıldı: TR\d{2} \*{4}/)).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    // Yeni hesap listede (sunucudan yeniden çekildi) ve seçili
    expect(router.state.location.search).toMatch(/^\?hesap=/);
    const card = screen.getByRole('region', { name: 'Seçili hesap' });
    expect(within(card).getByText('€0,00')).toBeInTheDocument();
  });

  it('istek sürerken düğme kilitli: çift tıklama tek hesap açar', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/accounts', async () => {
        calls++;
        await delay(100);
        return undefined; // asıl handler
      }),
    );
    const { user, dialog } = await openDialog();
    const submit = within(dialog).getByRole('button', { name: 'Hesap aç' });

    await user.dblClick(submit);

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(calls).toBe(1);
  });

  it('400 alan hatası ilgili alanın altında gösterilir, genel uyarı çıkmaz', async () => {
    server.use(
      http.post('*/api/accounts', () =>
        problem(400, 'Doğrulama hatası', {
          errors: { currency: ['Bu para biriminde yeni hesap açılamıyor.'] },
        }),
      ),
    );
    const { user, dialog } = await openDialog();

    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));

    expect(
      await within(dialog).findByText('Bu para biriminde yeni hesap açılamıyor.'),
    ).toBeVisible();
    expect(within(dialog).getByRole('radiogroup')).toHaveAccessibleDescription(
      'Bu para biriminde yeni hesap açılamıyor.',
    );
    // Alan hatası alanda; aynı mesaj genel uyarı olarak tekrar edilmez
    expect(within(dialog).queryByRole('alert')).not.toBeInTheDocument();
  });

  it('400 forma eşlenemeyen alan hatası sessizce yutulmaz (Gün 8 denetimi)', async () => {
    server.use(
      http.post('*/api/accounts', () =>
        problem(400, 'Doğrulama hatası', {
          detail: 'İstekte geçersiz alanlar var.',
          errors: { ownerId: ['Geçersiz'] },
        }),
      ),
    );
    const { user, dialog } = await openDialog();

    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'İstekte geçersiz alanlar var.',
    );
  });

  it('409 → modalın içinde ProblemDetail mesajı; modal açık kalır', async () => {
    server.use(
      http.post('*/api/accounts', () =>
        problem(409, 'Çakışma', { detail: 'Bu para biriminde zaten açık bir hesabın var.' }),
      ),
    );
    const { user, dialog } = await openDialog();

    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Bu para biriminde zaten açık bir hesabın var.',
    );
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });

  it('500 → genel mesaj; sunucunun iç hata ayrıntısı kullanıcıya gösterilmez', async () => {
    server.use(
      http.post('*/api/accounts', () =>
        HttpResponse.json(
          { status: 500, title: 'Internal Server Error', detail: 'PSQLException: relation x' },
          { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const { user, dialog } = await openDialog();

    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));

    const alert = await within(dialog).findByRole('alert');
    expect(alert).toHaveTextContent('Sunucuda beklenmeyen bir hata oluştu');
    expect(alert).not.toHaveTextContent('PSQLException');
  });
});
