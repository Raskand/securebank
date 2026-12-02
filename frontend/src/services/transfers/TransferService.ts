import { TransferSchema, type CreateTransferRequest, type Transfer } from '../../domain/transfer';
import type { HttpClient } from '../http/HttpClient';

export interface TransferService {
  /**
   * idempotencyKey ZORUNLU: aynı form gönderimi (çift tıklama, ağ hatası sonrası tekrar)
   * aynı anahtarla gelirse backend ikinci kez para göndermez, ilk sonucu döner.
   * Anahtar formun açıldığı anda bir kez üretilir (crypto.randomUUID()), her denemede değil.
   */
  create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer>;
  getById(id: string, signal?: AbortSignal): Promise<Transfer>;
}

export class HttpTransferService implements TransferService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer> {
    return this.#http.request('POST', '/transfers', {
      body: request,
      idempotencyKey,
      schema: TransferSchema,
    });
  }

  getById(id: string, signal?: AbortSignal): Promise<Transfer> {
    return this.#http.request('GET', `/transfers/${encodeURIComponent(id)}`, {
      schema: TransferSchema,
      signal,
    });
  }
}
