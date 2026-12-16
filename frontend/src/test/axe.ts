import axe from 'axe-core';

/**
 * Gün 14: erişilebilirlik denetimi (axe-core, Lighthouse'un erişilebilirlik puanının kullandığı motor). jsdom'da çizim
 * yok: renk kontrastı gibi görsel kurallar burada ölçülemez (axe onları "incomplete" sayar); onlar için gerçek
 * tarayıcıda Lighthouse (README "Erişilebilirlik"). Burası etiket, rol, ARIA, başlık sırası, form ilişkileri gibi
 * yapısal kuralları her PR'da makineyle kontrol eder.
 *
 * @returns ihlallerin okunur özeti (boşsa ihlal yok): "kural: açıklama (seçici)"
 */
export async function a11yViolations(root: Element = document.body): Promise<string[]> {
  const result = await axe.run(root, {
    resultTypes: ['violations'],
    rules: {
      // jsdom'da ölçülemez (bkz. yukarı); sayfa başlığı/landmark'lar uygulama kabuğunun işi ve ayrı test edilir
      'color-contrast': { enabled: false },
      region: { enabled: false },
    },
  });
  return result.violations.flatMap((v) =>
    v.nodes.map((n) => `${v.id}: ${v.help} (${n.target.join(' ')})`),
  );
}
