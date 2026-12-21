/// <reference lib="dom" />
// page.evaluate içindeki kod tarayıcıda çalışır: window/document tipleri için DOM kütüphanesi
import { expect, type Page } from '@playwright/test';

/**
 * Uygulama içi gezinme: `page.goto` sayfayı yeniden yükler ve MSW'nin bellekteki verisi (oturum, yapılan transfer)
 * sıfırlanır. React Router (data router) popstate'i dinler; adres değişir, sayfa yüklenmez.
 */
export async function go(page: Page, path: string) {
  await page.evaluate((to) => {
    window.history.pushState({}, '', to);
    window.dispatchEvent(new PopStateEvent('popstate'));
  }, path);
}

export async function login(page: Page, username = 'aras') {
  await page.goto('/login');
  await page.getByLabel('Kullanıcı adı').fill(username);
  await page.getByLabel('Şifre', { exact: true }).fill('Demo1234!');
  await page.getByRole('button', { name: 'Giriş yap' }).click();
  await expect(page).toHaveURL(username === 'admin' ? /\/(accounts|admin)/ : /\/accounts/);
}

/** 15.000 TL (OTP eşiği üstü) transfer başlatır; OTP ekranında bırakır. */
export async function startOtpTransfer(page: Page) {
  await go(page, '/transfer');
  await expect(page.getByRole('form', { name: 'Transfer formu' })).toBeVisible();
  await page.getByLabel('Alıcı IBAN').fill('TR640006200000000012345678');
  await page.getByLabel('Tutar').pressSequentially('15000');
  await page.getByRole('button', { name: 'Devam et' }).click();
  await page
    .getByRole('dialog', { name: 'Transferi onayla' })
    .getByRole('button', { name: 'Onayla' })
    .click();
  await expect(page.getByRole('heading', { name: 'Transfer onayı (OTP)' })).toBeVisible();
}

/** Yatay taşma yok: 375 px'te hiçbir öğe sayfayı yana kaydırmıyor. */
export async function expectNoHorizontalOverflow(page: Page, where: string) {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow, `${where}: yatay taşma ${String(overflow)} px`).toBeLessThanOrEqual(1);
}
