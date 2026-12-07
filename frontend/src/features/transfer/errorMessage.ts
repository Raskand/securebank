import type { AppError } from '../../services/http/errors';
import { userMessage } from '../../services/http/errors';

/**
 * İş sonucu OLMAYAN hatalar (FailureReason dışı). 401 burada görünmez: interceptor refresh dener, olmazsa oturum
 * kapanır (SessionWatcher). Diğerleri ProblemDetail'den, bazı kodlara daha net metin.
 */
export function transferErrorMessage(error: AppError): string {
  if (error.kind === 'api') {
    if (error.problem.code === 'IDEMPOTENCY_KEY_REUSED') {
      return 'Bu istek daha önce farklı bilgilerle gönderilmiş. Sayfayı yenileyip tekrar dene.';
    }
    if (error.status === 429) {
      return 'Çok sık deneme yapıldı. Biraz bekleyip tekrar dene.';
    }
    if (error.status === 403) {
      return 'Bu hesaptan transfer yetkin yok.';
    }
  }
  return userMessage(error);
}
