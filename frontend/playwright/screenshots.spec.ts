import { expect, test, type Page } from '@playwright/test';
import { go, login, startOtpTransfer } from './helpers.ts';

/**
 * Gün 20: README'deki ekran görüntüleri (docs/ekran-goruntuleri/). CI'da çalışmaz; yeniden üretmek için:
 *   SCREENSHOTS=1 npx playwright test playwright/screenshots.spec.ts
 * Sahte backend (MSW) verisiyle: görüntüdeki IBAN, tutar ve kullanıcılar demo verisi.
 */
test.skip(!process.env.SCREENSHOTS, 'Sadece SCREENSHOTS=1 ile');

const DIR = '../docs/ekran-goruntuleri';

async function shot(page: Page, name: string) {
  await page.waitForTimeout(300); // geçiş animasyonları bitsin
  await page.screenshot({ path: `${DIR}/${name}.png`, fullPage: true });
}

for (const [suffix, viewport] of [
  ['', { width: 1280, height: 800 }],
  ['-mobil', { width: 375, height: 812 }],
] as const) {
  test(`ekranlar${suffix}`, async ({ page }) => {
    await page.setViewportSize(viewport);
    await page.goto('/login');
    await expect(page.getByRole('button', { name: 'Giriş yap' })).toBeVisible();
    await shot(page, `01-giris${suffix}`);

    await login(page);
    await expect(page.getByText('TRY hesabı').first()).toBeVisible();
    await shot(page, `02-hesaplarim${suffix}`);
    if (!suffix) {
      await page.getByRole('button', { name: 'Koyu temaya geç' }).click();
      await shot(page, '08-koyu-tema');
      await page.getByRole('button', { name: 'Açık temaya geç' }).click();
    }

    await go(page, '/accounts/TR330006100519786457841326');
    await expect(page.getByRole('grid')).toBeVisible();
    await shot(page, `03-ekstre${suffix}`);

    await go(page, '/transfer');
    await page.getByLabel('Alıcı IBAN').fill('TR640006200000000012345678');
    await page.getByLabel('Tutar').pressSequentially('1250');
    await page.getByLabel('Açıklama').fill('Kira');
    await page.getByRole('button', { name: 'Devam et' }).click();
    await expect(page.getByRole('dialog', { name: 'Transferi onayla' })).toBeVisible();
    await shot(page, `04-transfer${suffix}`);
    await page
      .getByRole('dialog', { name: 'Transferi onayla' })
      .getByRole('button', { name: 'Onayla' })
      .click();
    await expect(page.getByRole('heading', { name: 'Dekont' })).toBeVisible();
    await shot(page, `06-dekont${suffix}`);

    await startOtpTransfer(page);
    await shot(page, `05-otp${suffix}`);

    await login(page, 'admin');
    await go(page, '/admin');
    await page.getByLabel('IBAN veya kullanıcı adı').fill('aras');
    await expect(page.getByRole('table', { name: 'Arama sonuçları' })).toBeVisible();
    await page.getByRole('button', { name: /^Dondur: TR33/ }).click();
    await page.getByLabel(/Gerekçe/).fill('Müşteri talebiyle geçici dondurma');
    await shot(page, `07-yonetici${suffix}`);
  });
}
