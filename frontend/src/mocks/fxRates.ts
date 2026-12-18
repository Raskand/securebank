import type { Currency } from '../domain/money';

/**
 * Gün 17: sahte backend'in kurları (MSW ve InMemory servis ortak). Backend'deki gibi tek yönde tutulur; ters yön
 * 1 ÷ kur. Hesap BigInt ile: önyüzde para/kur `number` ile çarpılmaz (backend sözleşmesinin taklidi de doğru olsun).
 */
const RATES: Partial<Record<`${Currency}_${Currency}`, string>> = {
  USD_TRY: '34.50000000',
  EUR_TRY: '37.25000000',
  USD_EUR: '0.92000000',
};

export const MOCK_RATE_DATE = '2026-12-18';
const SCALE = 8;
const ONE = 10n ** BigInt(SCALE);

function toUnits(decimal: string, scale: number): bigint {
  const [int = '0', frac = ''] = decimal.split('.');
  return BigInt(int + frac.padEnd(scale, '0').slice(0, scale));
}

function fromUnits(units: bigint, scale: number): string {
  const s = units.toString().padStart(scale + 1, '0');
  return `${s.slice(0, -scale)}.${s.slice(-scale)}`;
}

/** a ÷ b yuvarlaması HALF_EVEN (backend: RoundingMode.HALF_EVEN) */
function divHalfEven(a: bigint, b: bigint): bigint {
  const q = a / b;
  const r = a % b;
  const twice = r * 2n;
  if (twice > b || (twice === b && q % 2n === 1n)) return q + 1n;
  return q;
}

/** 1 from = ? to, 8 hane; yoksa null */
export function mockRate(from: Currency, to: Currency): string | null {
  if (from === to) return fromUnits(ONE, SCALE);
  const direct = RATES[`${from}_${to}`];
  if (direct) return direct;
  const inverse = RATES[`${to}_${from}`];
  return inverse ? fromUnits(divHalfEven(ONE * ONE, toUnits(inverse, SCALE)), SCALE) : null;
}

/** tutar (2 hane) × kur (8 hane) → 2 hane, AŞAĞI (backend: RoundingMode.DOWN, müşteriye kesirli kuruş ödenmez) */
export function convertAmount(amount: string, rate: string): string {
  const product = toUnits(amount, 2) * toUnits(rate, SCALE); // 10 hane
  return fromUnits(product / ONE, 2); // BigInt bölmesi sıfıra doğru keser (pozitifte aşağı)
}
