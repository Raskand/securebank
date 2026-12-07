/**
 * IBAN'ı ekranda maskeler: ilk 4 ve son 4 karakter görünür, araya 4'lü gruplar halinde * konur.
 * "TR330006100519786457841326" (26 karakter) → "TR33 **** **** **** **** **** 1326"
 * Not: Maskeleme sadece görüntü içindir; asıl koruma backend'in tam IBAN'ı gereksiz yere dönmemesidir.
 */
export function maskIban(iban: string): string {
  const clean = iban.replace(/\s+/g, '').toUpperCase();
  if (clean.length <= 8) return clean;
  const hiddenGroups = Math.ceil((clean.length - 8) / 4);
  return [clean.slice(0, 4), ...Array<string>(hiddenGroups).fill('****'), clean.slice(-4)].join(
    ' ',
  );
}

/** IBAN'ı okunur biçimde yazar: 4'lü gruplar. "TR330006100519786457841326" → "TR33 0006 1005 1978 6457 8413 26" */
export function formatIban(iban: string): string {
  const clean = iban.replace(/\s+/g, '').toUpperCase();
  return clean.replace(/(.{4})(?=.)/g, '$1 ');
}
