import { FxQuoteSchema, type FxQuote } from '../../domain/fx';
import type { Currency, DecimalString } from '../../domain/money';
import { convertAmount, MOCK_RATE_DATE, mockRate } from '../../mocks/fxRates';
import { ApiError } from '../http/errors';
import { delay } from '../mock/delay';
import type { FxService } from './FxService';

/** Gün 17: sahte kur servisi (mock modu). */
export class InMemoryFxService implements FxService {
  readonly #latencyMs: number;

  constructor(options: { latencyMs?: number } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
  }

  async quote(
    from: Currency,
    to: Currency,
    amount?: DecimalString,
    signal?: AbortSignal,
  ): Promise<FxQuote> {
    await delay(this.#latencyMs, signal);
    const rate = mockRate(from, to);
    if (!rate) throw new ApiError(503, { title: 'Kur alınamıyor', code: 'FX_RATE_UNAVAILABLE' });
    return FxQuoteSchema.parse({
      from,
      to,
      rate,
      rateDate: MOCK_RATE_DATE,
      ...(amount
        ? {
            amount: { amount, currency: from },
            converted: { amount: convertAmount(amount, rate), currency: to },
          }
        : {}),
    });
  }
}
