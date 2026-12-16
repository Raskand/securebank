import {
  FxBoardSchema,
  StockBoardSchema,
  type FxBoard,
  type StockBoard,
} from '../../domain/market';
import { buildFxBoard, buildStockBoard } from '../../mocks/market';
import { delay } from '../mock/delay';
import type { MarketService } from './MarketService';

/** HTTP'siz sahte servis (API_MODE=mock, birim testleri). Veri MSW ile ORTAK (mocks/market.ts). */
export class InMemoryMarketService implements MarketService {
  readonly #latencyMs: number;

  constructor(options: { latencyMs?: number } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
  }

  async getFx(signal?: AbortSignal): Promise<FxBoard> {
    await delay(this.#latencyMs, signal);
    return FxBoardSchema.parse(buildFxBoard());
  }

  async getStocks(signal?: AbortSignal): Promise<StockBoard> {
    await delay(this.#latencyMs, signal);
    return StockBoardSchema.parse(buildStockBoard());
  }
}
