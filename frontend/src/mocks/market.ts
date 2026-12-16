import type { FxBoard, Stock, StockBoard } from '../domain/market';

/**
 * Sahte piyasa verisi (MSW + InMemoryMarketService ortak). Backend'in saatlik topladığı verinin ŞEKLİNİ taklit eder;
 * değerler temsili. Tekrarlanabilir olsun diye sabit tohumlu sözde rastgele üreteç: her çalıştırmada aynı seri
 * (testler belirli değerleri doğrulayabilir), tarihler ise bugüne göre.
 *
 * Aritmetik TAM SAYI üzerinden (kur × 10⁴, fiyat × 10²): `0.1 + 0.2` hatası sahte veride de olmasın.
 */

/** mulberry32: küçük, tohumlu, deterministik üreteç (sadece sahte veri için; kriptografik değil). */
function rng(seed: number): () => number {
  let a = seed;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Tam sayı (ölçekli) → ondalık string: (512315, 4) → "51.2315", (-241, 4) → "-0.0241" */
export function scaled(units: number, scale: number): string {
  const negative = units < 0;
  const digits = String(Math.abs(units)).padStart(scale + 1, '0');
  const text = `${digits.slice(0, -scale)}.${digits.slice(-scale)}`;
  return negative ? `-${text}` : text;
}

/** Yüzde değişim, 2 hane, yarım yukarı (backend HALF_UP ile aynı): (241, 512074) → "0.05" */
export function percent(change: number, previous: number): string {
  if (previous === 0) return '0.00';
  const hundredths = Math.round((Math.abs(change) * 10_000) / previous);
  return scaled(change < 0 ? -hundredths : hundredths, 2);
}

/** Bugünden geriye `count` iş günü (hafta sonu yok, ECB/borsa gibi), eskiden yeniye, YYYY-MM-DD. */
function businessDays(count: number, today = new Date()): string[] {
  const days: string[] = [];
  const d = new Date(Date.UTC(today.getFullYear(), today.getMonth(), today.getDate()));
  while (days.length < count) {
    const weekday = d.getUTCDay();
    if (weekday !== 0 && weekday !== 6) days.unshift(d.toISOString().slice(0, 10));
    d.setUTCDate(d.getUTCDate() - 1);
  }
  return days;
}

/** `last` ile biten rastgele yürüyüş; adım en fazla değerin ±%0,6'sı. */
function walk(random: () => number, last: number, count: number, previous?: number): number[] {
  const values = [last];
  if (previous !== undefined) values.unshift(previous);
  while (values.length < count) {
    const head = values[0] ?? last;
    const step = Math.round(head * 0.006 * (random() * 2 - 1));
    values.unshift(Math.max(1, head - step));
  }
  return values;
}

const POINTS = 22; // ~1 ay iş günü

/** [base, quote, son kur × 10⁴, önceki kur × 10⁴]. Sıra backend FxPair ile aynı. */
const FX: readonly (readonly [string, string, number, number])[] = [
  ['USD', 'TRY', 512315, 512074],
  ['EUR', 'TRY', 550944, 554064],
  ['GBP', 'TRY', 653941, 652100],
  ['CHF', 'TRY', 587360, 588900],
  ['CNY', 'TRY', 76556, 76651],
  ['JPY', 'TRY', 3291, 3302],
  ['CAD', 'TRY', 370507, 369800],
  ['EUR', 'USD', 10754, 10820],
  ['USD', 'EUR', 9299, 9242],
  ['GBP', 'USD', 12764, 12731],
  ['USD', 'JPY', 1556800, 1549300],
  ['CNY', 'EUR', 1390, 1383],
];

export function buildFxBoard(now = new Date()): FxBoard {
  const random = rng(42);
  const dates = businessDays(POINTS, now);
  return {
    source: 'ECB (Frankfurter) · temsili veri',
    updatedAt: now.toISOString(),
    stale: false,
    pairs: FX.map(([base, quote, last, previous]) => {
      const values = walk(random, last, POINTS, previous);
      return {
        base,
        quote,
        rate: scaled(last, 4),
        change: scaled(last - previous, 4),
        changePct: percent(last - previous, previous),
        rateDate: dates.at(-1) ?? '',
        history: values.map((v, i) => ({ date: dates[i] ?? '', rate: scaled(v, 4) })),
      };
    }),
  };
}

/** BIST 100, 2026 4. çeyrek (backend V4 migration'ı ile aynı liste ve sıra). */
export const BIST100: readonly (readonly [string, string])[] = [
  ['ASELS', 'Aselsan'],
  ['BIMAS', 'BİM Mağazalar'],
  ['TUPRS', 'Tüpraş'],
  ['THYAO', 'Türk Hava Yolları'],
  ['AKBNK', 'Akbank'],
  ['YKBNK', 'Yapı ve Kredi Bankası'],
  ['EREGL', 'Ereğli Demir Çelik'],
  ['KCHOL', 'Koç Holding'],
  ['ISCTR', 'İş Bankası (C)'],
  ['GARAN', 'Garanti Bankası'],
  ['SAHOL', 'Sabancı Holding'],
  ['TCELL', 'Turkcell'],
  ['ASTOR', 'Astor Enerji'],
  ['CCOLA', 'Coca-Cola İçecek'],
  ['ENKAI', 'Enka İnşaat'],
  ['TAVHL', 'TAV Havalimanları'],
  ['SISE', 'Şişecam'],
  ['FROTO', 'Ford Otosan'],
  ['MGROS', 'Migros'],
  ['MPARK', 'MLP Sağlık'],
  ['PGSUS', 'Pegasus'],
  ['TOASO', 'Tofaş'],
  ['SASA', 'SASA Polyester'],
  ['EKGYO', 'Emlak Konut GYO'],
  ['AEFES', 'Anadolu Efes'],
  ['TRALT', 'Türk Altın İşletmeleri'],
  ['KRDMD', 'Kardemir (D)'],
  ['ENERY', 'Enerya Enerji'],
  ['HALKB', 'Halkbank'],
  ['ENJSA', 'Enerjisa Enerji'],
  ['GUBRF', 'Gübre Fabrikaları'],
  ['TTKOM', 'Türk Telekom'],
  ['BRSAN', 'Borusan Boru'],
  ['AHGAZ', 'Ahlatcı Doğalgaz'],
  ['TRMET', 'TR Anadolu Metal Madencilik'],
  ['PETKM', 'Petkim'],
  ['VAKBN', 'VakıfBank'],
  ['AGHOL', 'Anadolu Grubu Holding'],
  ['AKSEN', 'Aksa Enerji'],
  ['MAVI', 'Mavi Giyim'],
  ['OYAKC', 'Oyak Çimento'],
  ['GLYHO', 'Global Yatırım Holding'],
  ['TKFEN', 'Tekfen Holding'],
  ['ALARK', 'Alarko Holding'],
  ['ANSGR', 'Anadolu Sigorta'],
  ['DOHOL', 'Doğan Holding'],
  ['CIMSA', 'Çimsa'],
  ['RGYAS', 'Rönesans Gayrimenkul'],
  ['TABGD', 'TAB Gıda'],
  ['TURSG', 'Türkiye Sigorta'],
  ['RYSAS', 'Reysaş Lojistik'],
  ['AKSA', 'Aksa Akrilik'],
  ['AYGAZ', 'Aygaz'],
  ['CVKMD', 'CVK Maden'],
  ['SOKM', 'Şok Marketler'],
  ['ISMEN', 'İş Yatırım'],
  ['TRGYO', 'Torunlar GYO'],
  ['ULKER', 'Ülker Bisküvi'],
  ['OTKAR', 'Otokar'],
  ['TSKB', 'TSKB'],
  ['GLRMK', 'Gülermak Ağır Sanayi'],
  ['DOAS', 'Doğuş Otomotiv'],
  ['ISDMR', 'İskenderun Demir Çelik'],
  ['TTRAK', 'Türk Traktör'],
  ['ARCLK', 'Arçelik'],
  ['CWENE', 'CW Enerji'],
  ['TRENJ', 'TR Doğal Enerji'],
  ['ALBRK', 'Albaraka Türk'],
  ['HEKTS', 'Hektaş'],
  ['TCKRC', 'Kıraç Galvaniz'],
  ['ECILC', 'Eczacıbaşı İlaç'],
  ['CANTE', 'Çan2 Termik'],
  ['BTCIM', 'Batıçim'],
  ['ANHYT', 'Anadolu Hayat Emeklilik'],
  ['GRSEL', 'Gür-Sel Turizm'],
  ['SNGYO', 'Sinpaş GYO'],
  ['EGEEN', 'Ege Endüstri'],
  ['KCAER', 'Kocaer Çelik'],
  ['AKFYE', 'Akfen Yenilenebilir Enerji'],
  ['TUKAS', 'Tukaş'],
  ['BRYAT', 'Borusan Yatırım'],
  ['BERA', 'Bera Holding'],
  ['ALTNY', 'Altınay Savunma'],
  ['ENTRA', 'IC Enterra Yenilenebilir Enerji'],
  ['FENER', 'Fenerbahçe Futbol'],
  ['ODAS', 'Odaş Elektrik'],
  ['EGGUB', 'Ege Gübre'],
  ['LMKDC', 'Limak Doğu Anadolu Çimento'],
  ['GWIND', 'Galata Wind Enerji'],
  ['PAHOL', 'Pasifik Holding'],
  ['ECZYT', 'Eczacıbaşı Yatırım'],
  ['KARSN', 'Karsan Otomotiv'],
  ['KORDS', 'Kordsa'],
  ['OBAMS', 'Oba Makarnacılık'],
  ['EUREN', 'Europen Endüstri'],
  ['ZOREN', 'Zorlu Enerji'],
  ['KATMR', 'Katmerciler'],
  ['AKCNS', 'Akçansa'],
  ['VESTL', 'Vestel'],
  ['BINHO', '1000 Yatırımlar Holding'],
];

/** Testlerin doğruladığı sabit değerler: THYAO 288,50 → 292,25 (+%1,30) */
const FIXED: Record<string, readonly [number, number]> = {
  THYAO: [29225, 28850],
  ASELS: [29700, 30000],
};

export function buildStockBoard(now = new Date()): StockBoard {
  const random = rng(7);
  const stocks: Stock[] = BIST100.map(([symbol, name]) => {
    const [last, previous] =
      FIXED[symbol] ??
      (() => {
        const price = Math.round(1_000 + random() * 50_000); // 10,00–510,00 ₺
        return [price, Math.round(price * (1 + (random() * 2 - 1) * 0.05))] as const;
      })();
    const history = walk(random, last, POINTS, previous);
    return {
      symbol,
      name,
      currency: 'TRY',
      price: scaled(last, 2),
      change: scaled(last - previous, 2),
      changePct: percent(last - previous, previous),
      volume: String(Math.round(100_000 + random() * 80_000_000)),
      marketTime: now.toISOString(),
      history: history.map((v) => scaled(v, 2)),
    };
  });
  return {
    index: 'BIST 100',
    source: 'Yahoo Finance · temsili veri',
    updatedAt: now.toISOString(),
    stale: false,
    stocks,
  };
}
