/**
 * Sahte backend için geçerli (mod-97 kontrol haneli) TR IBAN üretir. Gerçek backend'de IBAN'ı banka üretir (Gün 9).
 *
 * TR IBAN: TR + 2 kontrol hanesi + 5 banka kodu + 1 rezerv (0) + 16 hesap no = 26 karakter.
 * Kontrol hanesi: ülke kodu sona taşınır, harfler sayıya çevrilir (T=29, R=27), 98 − (sayı mod 97).
 */
const BANK_CODE = '00061'; // örnek banka kodu

export function generateTrIban(random: () => number = Math.random): string {
  let account = '';
  for (let i = 0; i < 16; i++) account += Math.floor(random() * 10).toString();
  const bban = `${BANK_CODE}0${account}`;
  const check = 98n - (BigInt(`${bban}292700`) % 97n);
  return `TR${check.toString().padStart(2, '0')}${bban}`;
}

/** mod-97 doğrulaması (testler için): geçerli IBAN'da sonuç 1'dir. */
export function isValidIbanChecksum(iban: string): boolean {
  const rearranged = iban.slice(4) + iban.slice(0, 4);
  const digits = rearranged.replace(/[A-Z]/g, (ch) => (ch.charCodeAt(0) - 55).toString());
  return BigInt(digits) % 97n === 1n;
}
