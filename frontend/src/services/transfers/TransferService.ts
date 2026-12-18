import {
  TransferSchema,
  type CreateTransferRequest,
  type OtpCode,
  type Transfer,
} from '../../domain/transfer';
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
  /**
   * Gün 17: SMS koduyla onay. Doğru → COMPLETED transfer. Hatalı → ApiError 422 OTP_INVALID (remainingAttempts),
   * süre doldu → 410 OTP_EXPIRED, 3. hata → 409 TRANSFER_CANCELLED.
   */
  confirm(id: string, code: OtpCode): Promise<Transfer>;
  /** Gün 17: yeni kod; yanıt kalan süre ve hakla birlikte transfer. En çok 3 gönderim (429 OTP_RESEND_LIMIT). */
  resendOtp(id: string): Promise<Transfer>;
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

  confirm(id: string, code: OtpCode): Promise<Transfer> {
    return this.#http.request('POST', Endpoints.transfers.confirm(id), {
      body: { code },
      schema: TransferSchema,
    });
  }

  resendOtp(id: string): Promise<Transfer> {
    return this.#http.request('POST', Endpoints.transfers.resendOtp(id), {
      schema: TransferSchema,
    });
  }
}
