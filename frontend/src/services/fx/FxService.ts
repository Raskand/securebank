import { FxQuoteSchema, type FxQuote } from '../../domain/fx';
import type { Currency, DecimalString } from '../../domain/money';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Gün 17: döviz transferi önizlemesi (kur + karşı tutar backend'de hesaplanır). */
export interface FxService {
  quote(
    from: Currency,
    to: Currency,
    amount?: DecimalString,
    signal?: AbortSignal,
  ): Promise<FxQuote>;
}

export class HttpFxService implements FxService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  quote(
    from: Currency,
    to: Currency,
    amount?: DecimalString,
    signal?: AbortSignal,
  ): Promise<FxQuote> {
    return this.#http.request('GET', Endpoints.fx.quote, {
      query: amount ? { from, to, amount } : { from, to },
      schema: FxQuoteSchema,
      signal,
    });
  }
}
