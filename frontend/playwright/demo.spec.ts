import { expect, test } from '@playwright/test';
import { go, login, startOtpTransfer } from './helpers.ts';

/**
 * Gün 20: mülakat demo senaryosunun UI provası (docs/demo-senaryosu.md). Sahte backend (MSW) ile, gerçek tarayıcıda:
 * hesap kilidi → giriş → transfer → dekont → yüksek tutarda OTP. Idempotency ve eşzamanlılık adımları backend'de
 * (curl ve ConcurrencyTest), belgeye yazılı.
 */
test('demo: kilit → transfer → dekont → OTP', async ({ page }) => {
  // 1. 5 hatalı deneme: 6. denemede hesap kilitli (423), doğru şifre de kabul edilmez
  await page.goto('/login');
  for (let i = 0; i < 5; i++) {
    await page.getByLabel('Kullanıcı adı').fill('admin');
    await page.getByLabel('Şifre', { exact: true }).fill('yanlis-sifre');
    await page.getByRole('button', { name: 'Giriş yap' }).click();
    await expect(page.getByRole('alert')).toBeVisible();
  }
  await page.getByLabel('Şifre', { exact: true }).fill('Demo1234!');
  await page.getByRole('button', { name: 'Giriş yap' }).click();
  await expect(page.getByRole('alert')).toContainText(/hatalı deneme|kilit/i);
  await expect(page).toHaveURL(/\/login/);

  // 2–3. Başka kullanıcıyla giriş ve transfer → dekont
  await login(page);
  await go(page, '/transfer');
  await page.getByLabel('Alıcı IBAN').fill('TR640006200000000012345678');
  await page.getByLabel('Tutar').pressSequentially('250');
  await page.getByRole('button', { name: 'Devam et' }).click();
  await page
    .getByRole('dialog', { name: 'Transferi onayla' })
    .getByRole('button', { name: 'Onayla' })
    .click();
  await expect(page.getByRole('heading', { name: 'Dekont' })).toBeVisible();
  await expect(page.getByLabel('Transfer bilgileri')).toContainText('₺250,00');

  // 5. Yüksek tutar (15.000 TL > 10.000): OTP ekranı; hatalı kodda kalan hak düşer, para çıkmaz
  await startOtpTransfer(page);
  await page.getByRole('textbox', { name: 'Kod hanesi 1/6' }).click();
  await page.keyboard.type('000000');
  await page.getByRole('button', { name: 'Onayla' }).click();
  const message = page.getByText(/Kod hatalı|Kalan deneme hakkın/).first();
  await expect(message).toBeVisible();
});
