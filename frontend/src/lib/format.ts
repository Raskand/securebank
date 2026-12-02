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
