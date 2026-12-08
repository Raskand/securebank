import { MarketOverviewSchema, type MarketOverview } from '../../domain/market';
import { seedMarket } from '../../mocks/market';
import { delay } from '../mock/delay';
import type { MarketService } from './MarketService';

/** Seed şemadan geçirilir: sözleşmeye uymayan sahte veri açılışta patlar. */
const SEED: MarketOverview = MarketOverviewSchema.parse(seedMarket);

export class InMemoryMarketService implements MarketService {
  readonly #latencyMs: number;
  readonly #data: MarketOverview;

  constructor(options: { latencyMs?: number; data?: MarketOverview } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
    this.#data = options.data ?? SEED;
  }

  async getOverview(signal?: AbortSignal): Promise<MarketOverview> {
    await delay(this.#latencyMs, signal);
    return this.#data;
  }
}
