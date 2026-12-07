import type { Transfer, TransferResult } from '../../domain/transfer';
import { FailureReasonSchema } from '../../domain/transfer';
import { isAppError } from '../http/errors';

/**
 * SÖZLEŞME KARARI (Gün 2 denetimi): HTTP API'de başarı `201 + Transfer`, iş hatası `4xx + ProblemDetail`
 * (`code` = backend `FailureReason`). Backend'deki `sealed TransferResult` SERVİS KATMANININ iç tipidir; controller onu
 * HTTP'ye çevirir (`Failed` → ProblemDetail). Önyüzdeki `TransferResult` union'ı da API tipi değil, bu adaptörün çıktısıdır:
 * ekran kodu exhaustive `switch (result.outcome)` yazabilsin diye.
 *
 * Neden 200 + { outcome: 'FAILED' } değil? HTTP semantiği (409 yetersiz bakiye, 423 bloke) proxy'ler, log'lar, izleme ve
 * TanStack Query'nin `onError`'u tarafından anlaşılır; her yanıtı 200 yapmak hatayı gövdeye gömer.
 *
 * Teknik hatalar (ağ, 5xx, sözleşme ihlali, FailureReason dışı kodlar) sonuç DEĞİLDİR: yeniden fırlatılır.
 */
export async function toTransferResult(request: Promise<Transfer>): Promise<TransferResult> {
  try {
    return { outcome: 'SUCCESS', transfer: await request };
  } catch (error) {
    if (isAppError(error) && error.kind === 'api') {
      const reason = FailureReasonSchema.safeParse(error.problem.code);
      if (reason.success) {
        return {
          outcome: 'FAILED',
          reason: reason.data,
          message: error.problem.detail ?? error.message,
        };
      }
    }
    throw error;
  }
}
