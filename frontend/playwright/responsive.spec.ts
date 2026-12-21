import { expect, test } from '@playwright/test';
import { expectNoHorizontalOverflow, go, login, startOtpTransfer } from './helpers.ts';

/**
 * Gün 20: tüm ekranlar mobilde (375 px, iPhone SE/mini genişliği) yatay taşmasız ve kullanılabilir. Masaüstü zaten
 * smoke testinde. Kullanıcı ekranları müşteriyle, yönetici ekranı ayrı oturumla.
 */
test.use({ viewport: { width: 375, height: 812 }, isMobile: true, hasTouch: true });

test('müşteri ekranları 375 px’te taşmıyor', async ({ page }) => {
  await login(page);
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Hesaplarım');

  await go(page, '/accounts/TR330006100519786457841326');
  await expect(page.getByRole('grid')).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Hesap detayı / ekstre');

  await startOtpTransfer(page);
  await expectNoHorizontalOverflow(page, 'OTP');

  await go(page, '/transfer');
  await expect(page.getByRole('form', { name: 'Transfer formu' })).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Transfer');

  // Mobil menü açılıp kapanıyor
  await page.getByRole('button', { name: 'Menüyü aç' }).click();
  await expect(page.getByRole('navigation', { name: 'Ana menü' }).first()).toBeVisible();
});

test('dekont ve yönetici ekranı 375 px’te taşmıyor', async ({ page }) => {
  await login(page);
  await go(page, '/transfer');
  await page.getByLabel('Alıcı IBAN').fill('TR640006200000000012345678');
  await page.getByLabel('Tutar').pressSequentially('50');
  await page.getByRole('button', { name: 'Devam et' }).click();
  await page
    .getByRole('dialog', { name: 'Transferi onayla' })
    .getByRole('button', { name: 'Onayla' })
    .click();
  await expect(page.getByRole('heading', { name: 'Dekont' })).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Dekont');

  await login(page, 'admin');
  await go(page, '/admin');
  await page.getByLabel('IBAN veya kullanıcı adı').fill('aras');
  await expect(page.getByRole('table', { name: 'Arama sonuçları' })).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Yönetici');
});
