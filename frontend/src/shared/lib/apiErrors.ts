import type { FieldValues, Path, UseFormSetError } from 'react-hook-form';
import { isAppError, userMessage, type AppError } from '../../services/http/errors';

/**
 * Gün 8: ProblemDetail → kullanıcıya gösterim. İki kanal var:
 *  1. Alan hataları (400 + `errors`): formdaki ilgili alanın altında (applyFieldErrors).
 *  2. Diğerleri (404/409/423/429/5xx): genel bildirim (Snackbar), MutationErrorNotifier üzerinden.
 *
 * 401 → refresh akışı, 403 → forbiddenInterceptor, 503 → AvailabilityBanner zaten ele alıyor: burada tekrar
 * gösterilmez (aynı hata için iki mesaj olmasın).
 */

export type Toast = { severity: 'warning' | 'error'; message: string };

const HANDLED_ELSEWHERE = new Set([401, 403, 503]);

/** Alan hatası var mı? (Spring: MethodArgumentNotValidException → ProblemDetail.errors) */
export function hasFieldErrors(error: AppError): boolean {
  return (
    error.kind === 'api' &&
    error.status === 400 &&
    Object.keys(error.problem.errors ?? {}).length > 0
  );
}

/**
 * Genel bildirimde gösterilecek mesaj; gösterilmeyecekse null.
 *
 * 400 alan hataları da mesaj üretir (Gün 8 denetimi: önceden null dönüyordu; forma eşlenemeyen bir alan hatası,
 * ör. `ownerId`, hiçbir yerde görünmüyordu). Alanları formuna yazan bileşen `meta: { errorHandling: 'local' }` ile
 * merkezi bildirimden çıkar ve eşleyemediği durumda bu mesajı kendisi gösterir.
 */
export function toastFor(error: unknown): Toast | null {
  if (!isAppError(error)) return { severity: 'error', message: 'Beklenmeyen bir hata oluştu.' };
  if (error.kind !== 'api') return { severity: 'error', message: userMessage(error) };
  if (HANDLED_ELSEWHERE.has(error.status)) return null;

  const detail = error.problem.detail;
  switch (error.status) {
    case 400:
      return { severity: 'warning', message: detail ?? 'İstek geçersiz.' };
    case 404:
      return { severity: 'warning', message: detail ?? 'Kayıt bulunamadı.' };
    case 409:
      return {
        severity: 'warning',
        message: detail ?? 'İşlem başka bir işlemle çakıştı. Güncel veriyle tekrar dene.',
      };
    case 423:
      return { severity: 'warning', message: detail ?? 'Hesap geçici olarak kilitli.' };
    case 429:
      return {
        severity: 'warning',
        message: 'Çok fazla işlem denemesi, lütfen bir dakika bekleyin.',
      };
  }
  // 5xx: sunucunun detail'i GÖSTERİLMEZ (iç hata mesajı, SQL, sınıf adı sızabilir)
  if (error.status >= 500) {
    return { severity: 'error', message: 'Sunucuda beklenmeyen bir hata oluştu. Tekrar dene.' };
  }
  return { severity: 'warning', message: detail ?? 'İşlem başarısız oldu.' };
}

/**
 * 400 alan hatalarını react-hook-form alanlarına yazar. Sadece formda olan alanlar yazılır; bilinmeyen bir alan
 * (ör. backend'in `ownerId`'si) form hatası olmaz, false döner ve çağıran genel mesaj gösterir.
 *
 * `aliases`: backend'in alan yolu formdakinden farklıysa (Gün 9: Spring iç içe DTO'da `amount.amount` der, formda
 * tek bir `amount` alanı var).
 * @returns en az bir alan hatası yazıldıysa true
 */
export function applyFieldErrors<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  fields: readonly Path<T>[],
  aliases: Readonly<Record<string, Path<T>>> = {},
): boolean {
  if (!isAppError(error) || !hasFieldErrors(error) || error.kind !== 'api') return false;
  let applied = false;
  for (const [backendField, messages] of Object.entries(error.problem.errors ?? {})) {
    const field = aliases[backendField] ?? backendField;
    const match = fields.find((f) => f === field);
    const message = messages[0];
    if (match && message) {
      setError(match, { type: 'server', message }, { shouldFocus: !applied });
      applied = true;
    }
  }
  return applied;
}
