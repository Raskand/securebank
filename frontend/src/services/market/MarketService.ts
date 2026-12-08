import { MarketOverviewSchema, type MarketOverview } from '../../domain/market';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Piyasa özeti: döviz kurları, piyasa verileri, en çok işlem gören hisseler. */
export interface MarketService {
  getOverview(signal?: AbortSignal): Promise<MarketOverview>;
}

export class HttpMarketService implements MarketService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  getOverview(signal?: AbortSignal): Promise<MarketOverview> {
    return this.#http.request('GET', Endpoints.markets.overview, {
      schema: MarketOverviewSchema,
      signal,
    });
  }
}
