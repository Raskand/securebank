/**
 * SADECE sahte backend (MSW) için ondalık aritmetik: tutarlar kuruş cinsinden BigInt'e çevrilir.
 * Bu kod "sunucu tarafını" taklit ediyor; gerçek uygulamada bu hesapları Java'da BigDecimal yapar.
 * Önyüz bileşenleri tutarlarla ASLA aritmetik yapmaz (bkz. frontend/README.md → "Para").
 */
export function toCents(amount: string): bigint {
  const negative = amount.startsWith('-');
  const [whole = '0', fraction = ''] = amount.replace('-', '').split('.');
  const cents = BigInt(whole) * 100n + BigInt((fraction + '00').slice(0, 2));
  return negative ? -cents : cents;
}

export function fromCents(cents: bigint): string {
  const negative = cents < 0n;
  const abs = negative ? -cents : cents;
  return `${negative ? '-' : ''}${String(abs / 100n)}.${(abs % 100n).toString().padStart(2, '0')}`;
}
