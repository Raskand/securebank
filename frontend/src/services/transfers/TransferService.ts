import { TransferSchema, type CreateTransferRequest, type Transfer } from '../../domain/transfer';
import { Endpoints } from '../http/endpoints';
import type { DownloadedFile, HttpClient } from '../http/HttpClient';

export interface TransferService {
  /**
   * idempotencyKey ZORUNLU: aynı form gönderimi (çift tıklama, ağ hatası sonrası tekrar)
   * aynı anahtarla gelirse backend ikinci kez para göndermez, ilk sonucu döner.
   * Anahtar formun açıldığı anda bir kez üretilir (crypto.randomUUID()), her denemede değil.
   */
  create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer>;
  getById(id: string, signal?: AbortSignal): Promise<Transfer>;
  /** Dekont PDF'i (Gün 5). */
  downloadReceipt(id: string): Promise<DownloadedFile>;
}

export class HttpTransferService implements TransferService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer> {
    return this.#http.request('POST', Endpoints.transfers.create, {
      body: request,
      idempotencyKey,
      schema: TransferSchema,
    });
  }

  getById(id: string, signal?: AbortSignal): Promise<Transfer> {
    return this.#http.request('GET', Endpoints.transfers.detail(id), {
      schema: TransferSchema,
      signal,
    });
  }

  downloadReceipt(id: string): Promise<DownloadedFile> {
    return this.#http.download('GET', Endpoints.transfers.receiptPdf(id));
  }
}
