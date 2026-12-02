import { TransferSchema, type CreateTransferRequest, type Transfer } from '../../domain/transfer';
import { ApiError } from '../http/errors';
import type { DownloadedFile } from '../http/HttpClient';
import { delay } from '../mock/delay';
import type { TransferService } from './TransferService';

/**
 * Sahte transfer servisi. Backend'deki idempotency davranışını taklit eder:
 * aynı anahtarla gelen ikinci istek yeni transfer oluşturmaz, ilkini döner.
 * (Bakiyeleri değiştirmez; o iş backend'in transaction'ı içinde yapılır.)
 */
export class InMemoryTransferService implements TransferService {
  readonly #byId = new Map<string, Transfer>();
  readonly #byIdempotencyKey = new Map<string, Transfer>();
  readonly #latencyMs: number;

  constructor(options: { latencyMs?: number } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
  }

  async create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer> {
    await delay(this.#latencyMs);

    const existing = this.#byIdempotencyKey.get(idempotencyKey);
    if (existing) return existing;

    const transfer = TransferSchema.parse({
      id: crypto.randomUUID(),
      fromIban: request.fromIban,
      toIban: request.toIban,
      amount: request.amount,
      status: 'PENDING_OTP',
      createdAt: new Date().toISOString(),
    });
    this.#byId.set(transfer.id, transfer);
    this.#byIdempotencyKey.set(idempotencyKey, transfer);
    return transfer;
  }

  async getById(id: string, signal?: AbortSignal): Promise<Transfer> {
    await delay(this.#latencyMs, signal);
    const transfer = this.#byId.get(id);
    if (!transfer) throw new ApiError(404, { title: 'Transfer bulunamadı' });
    return transfer;
  }

  async downloadReceipt(id: string): Promise<DownloadedFile> {
    const transfer = await this.getById(id);
    const text = `SecureBank dekont\nTransfer: ${transfer.id}\nTutar: ${transfer.amount.amount} ${transfer.amount.currency}`;
    return {
      blob: new Blob([text], { type: 'text/plain' }),
      fileName: `dekont-${transfer.id}.txt`,
      contentType: 'text/plain',
    };
  }
}
