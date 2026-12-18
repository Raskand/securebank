import type { AppError } from '../../services/http/errors';
import { userMessage } from '../../services/http/errors';

/**
 * İş sonucu OLMAYAN hatalar (FailureReason dışı). 401 burada görünmez: interceptor refresh dener, olmazsa oturum
 * kapanır (SessionWatcher). Diğerleri ProblemDetail'den, bazı kodlara daha net metin.
 */
export function transferErrorMessage(error: AppError): string {
  if (error.kind === 'api') {
    if (error.problem.code === 'IDEMPOTENCY_KEY_REUSED') {
      // Aynı anahtar + farklı gövde: sonucu belirsiz kalan ÖNCEKİ istek backend'de işlenmiş demektir
      return 'Önceki transferin işlendiği anlaşılıyor, bu istek gönderilmedi. Hesap hareketlerini kontrol et.';
    }
    if (error.status === 429) {
      // Gün 17: backend dakikalık transfer sınırı (TOO_MANY_REQUESTS + Retry-After)
      return 'Çok fazla işlem denemesi, lütfen bir dakika bekleyin.';
    }
    if (error.status === 403) {
      return 'Bu hesaptan transfer yetkin yok.';
    }
  }
  return userMessage(error);
}

/** Sonucu belirsiz hata (timeout, 5xx) sonrası gösterilecek metin. "Tekrar dene" DEMEZ. */
export const UNCERTAIN_MESSAGE =
  'İşlemin sonucu doğrulanamadı. Tekrar göndermeden önce hesap hareketlerini kontrol et. ' +
  'Bu sekmede aynı bilgilerle tekrar gönderirsen çift transfer olmaz.';
