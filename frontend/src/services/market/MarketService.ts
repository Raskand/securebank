import {
  FxBoardSchema,
  StockBoardSchema,
  type FxBoard,
  type StockBoard,
} from '../../domain/market';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Piyasa verisi: kurlar ve BIST 100. Backend saatlik toplar ve DB'den okur; burası sadece okur. */
export interface MarketService {
  getFx(signal?: AbortSignal): Promise<FxBoard>;
  getStocks(signal?: AbortSignal): Promise<StockBoard>;
}

export class HttpMarketService implements MarketService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  getFx(signal?: AbortSignal): Promise<FxBoard> {
    return this.#http.request('GET', Endpoints.markets.fx, { schema: FxBoardSchema, signal });
  }

  getStocks(signal?: AbortSignal): Promise<StockBoard> {
    return this.#http.request('GET', Endpoints.markets.stocks, {
      schema: StockBoardSchema,
      signal,
    });
  }
}
