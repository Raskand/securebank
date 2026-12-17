import { expect, test } from '@playwright/test';

/**
 * Gün 16: giriş → hesap aç → transfer → ekstre, gerçek tarayıcıda (MSW sahte backend'i, demo kullanıcı).
 *
 * Sayfalar arası geçişler uygulamanın kendi bağlantılarıyla: `page.goto` sayfayı yeniden yükler ve sahte backend'in
 * bellekteki verisi (açılan hesap, yapılan transfer) sıfırlanırdı. Kullanıcı da adres çubuğuna yazmıyor.
 */
test('giriş → hesap aç → transfer → ekstre', async ({ page }) => {
  // 1. Giriş
  await page.goto('/login');
  await page.getByLabel('Kullanıcı adı').fill('aras');
  await page.getByLabel('Şifre', { exact: true }).fill('Demo1234!');
  await page.getByRole('button', { name: 'Giriş yap' }).click();
  await expect(page).toHaveURL(/\/accounts/);

  // 2. EUR hesabı aç
  await page.getByRole('button', { name: 'Hesap aç' }).click();
  const dialog = page.getByRole('dialog', { name: 'Yeni hesap aç' });
  await dialog.getByRole('radio', { name: /Euro/ }).check();
  await dialog.getByRole('button', { name: 'Hesap aç' }).click();
  await expect(page.getByText(/EUR hesabın açıldı/)).toBeVisible();

  // 3. Transfer: menüden; gönderen varsayılan olarak ilk aktif hesap (TRY)
  await page.getByRole('link', { name: 'Para Transferi' }).click();
  await expect(page.getByRole('form', { name: 'Transfer formu' })).toBeVisible();
  await page.getByLabel('Alıcı IBAN').fill('TR640006200000000012345678');
  await page.getByLabel('Tutar').pressSequentially('125,5');
  await page.getByRole('button', { name: 'Devam et' }).click();
  const confirm = page.getByRole('dialog', { name: 'Transferi onayla' });
  await expect(confirm).toContainText('₺125,50');
  await confirm.getByRole('button', { name: 'Onayla' }).click();
  await expect(page.getByRole('heading', { name: 'Dekont' })).toBeVisible();

  // 4. Ekstre: Hesaplarım → TRY hesabının detayı; yeni transfer en üstte
  await page.getByRole('link', { name: 'Hesaplarım' }).first().click();
  await page.getByRole('link', { name: 'Hesap detayı' }).click();
  await expect(page.getByRole('grid').getByRole('row').nth(1)).toContainText('125,50');
});
