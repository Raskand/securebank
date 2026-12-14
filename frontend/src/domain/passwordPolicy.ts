/**
 * Gün 13: şifre politikası, backend `PasswordPolicy` ile AYNI kurallar, aynı sıra ve aynı kimlikler (sözleşme testi:
 * kural kimlikleri Java dosyasından okunup karşılaştırılır). Önyüzdeki kontrol kullanıcı deneyimi içindir (canlı kontrol
 * listesi); asıl kontrol backend'de.
 */
export const PASSWORD_MIN_LENGTH = 10;
export const PASSWORD_MAX_LENGTH = 64;

export interface PasswordRule {
  id: string;
  message: string;
  test: (password: string, username: string) => boolean;
}

export const PASSWORD_RULES: readonly PasswordRule[] = [
  {
    id: 'MIN_LENGTH',
    message: `En az ${String(PASSWORD_MIN_LENGTH)} karakter`,
    // .length = UTF-16 birimi, Java'daki String.length() ile aynı sayım
    test: (p) => p.length >= PASSWORD_MIN_LENGTH,
  },
  {
    id: 'MAX_LENGTH',
    message: `En fazla ${String(PASSWORD_MAX_LENGTH)} karakter`,
    test: (p) => p.length <= PASSWORD_MAX_LENGTH,
  },
  { id: 'LOWERCASE', message: 'En az bir küçük harf', test: (p) => /\p{Ll}/u.test(p) },
  { id: 'UPPERCASE', message: 'En az bir büyük harf', test: (p) => /\p{Lu}/u.test(p) },
  { id: 'DIGIT', message: 'En az bir rakam', test: (p) => /\p{Nd}/u.test(p) },
  {
    id: 'SYMBOL',
    message: 'En az bir özel karakter (! . - _ @ # gibi)',
    test: (p) => /[^\p{L}\p{N}\s]/u.test(p),
  },
  {
    id: 'NOT_USERNAME',
    message: 'Kullanıcı adını içermemeli',
    test: (p, u) =>
      u.trim() === '' || !p.toLocaleLowerCase('tr').includes(u.trim().toLocaleLowerCase('tr')),
  },
];

/** Sağlanmayan kuralların mesajları. */
export function passwordViolations(password: string, username: string): string[] {
  return PASSWORD_RULES.filter((r) => !r.test(password, username)).map((r) => r.message);
}
