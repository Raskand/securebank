/**
 * Ondalık STRING tutarlar için tam sayı (BigInt) yardımcıları. `number` ile para karşılaştırılmaz:
 * `0.1 + 0.2 !== 0.3` ve 2^53 üstü tutarlar kesinlik kaybeder. Kuruş cinsinden BigInt'te ikisi de olmaz.
 * (Java'daki `BigDecimal.compareTo`'nun önyüz karşılığı.)
 */
const DECIMAL = /^(0|[1-9]\d*)(\.\d{1,2})?$/;

/** "1250.5" → 125050n (2 hane). Biçim bozuksa null. */
export function toMinorUnits(amount: string, fractionDigits = 2): bigint | null {
  if (!DECIMAL.test(amount)) return null;
  const [whole = '0', fraction = ''] = amount.split('.');
  return BigInt(whole + fraction.padEnd(fractionDigits, '0'));
}

/**
 * Kullanıcının yazdığı tutarı API biçimine çevirir: "1.250,50" / "1250,5" / "1250.50" → "1250.50".
 * Türkçe klavyede ondalık ayırıcı virgüldür. Binlik ayırıcı nokta da kabul edilir (son ayırıcı ondalıktır).
 * Biçim tanınmazsa null.
 */
export function parseUserAmount(input: string): string | null {
  const trimmed = input.trim().replace(/\s/g, '');
  if (trimmed === '') return null;
  let normalized: string;
  if (trimmed.includes(',')) {
    // Türkçe: virgül ondalık, noktalar SADECE doğru yerde binlik ("12.345,67"). "12.345,6.7" gibi girdiler reddedilir:
    // noktaları körlemesine silmek onu 12345.67 yapardı.
    if (!/^(\d+|\d{1,3}(\.\d{3})+),\d{1,2}$/.test(trimmed)) return null;
    normalized = trimmed.replace(/\./g, '').replace(',', '.');
  } else if (/^\d{1,3}(\.\d{3})+$/.test(trimmed)) {
    normalized = trimmed.replace(/\./g, ''); // "1.250" → 1250 (binlik)
  } else {
    normalized = trimmed;
  }
  if (!/^\d+(\.\d{1,2})?$/.test(normalized)) return null;
  const [whole = '0', fraction] = normalized.split('.');
  const cleanWhole = whole.replace(/^0+(?=\d)/, '');
  return fraction === undefined ? `${cleanWhole}.00` : `${cleanWhole}.${fraction.padEnd(2, '0')}`;
}

/**
 * İki ondalık STRING'i (işaretli, farklı hane sayılı) BigInt ile karşılaştırır: negatif → a<b, 0 → eşit, pozitif → a>b.
 * Tablo sıralaması için (fiyat, yüzde, hacim). `Number()` ile sıralamak 2^53 üstünde ya da çok haneli kesirlerde yanılır.
 */
export function compareDecimal(a: string, b: string): number {
  const parse = (v: string) => {
    const negative = v.startsWith('-');
    const [whole = '0', fraction = ''] = (negative ? v.slice(1) : v).split('.');
    return { negative, whole, fraction };
  };
  const x = parse(a);
  const y = parse(b);
  const digits = Math.max(x.fraction.length, y.fraction.length);
  const toBig = (p: ReturnType<typeof parse>) => {
    const n = BigInt(p.whole + p.fraction.padEnd(digits, '0'));
    return p.negative ? -n : n;
  };
  const diff = toBig(x) - toBig(y);
  return diff === 0n ? 0 : diff < 0n ? -1 : 1;
}
