import type { CreateTransferRequest } from '../../domain/transfer';

/**
 * Sonucu belirsiz kalan transferin kaydı (sessionStorage, sekmeye özel). İçinde SADECE idempotency anahtarı ve isteğin
 * SHA-256 özeti var: IBAN, tutar, açıklama düz metin olarak saklanmaz (Gün 6 denetimi). Özet sadece "aynı istek mi?"
 * karşılaştırması için.
 */
const STORE = 'securebank.transfer.uncertain';

export type UncertainTransfer = { key: string; digest: string };

/**
 * İsteğin TUZLU SHA-256 özeti (hex). Tuz = aynı kayıttaki rastgele idempotency anahtarı (Gün 6 fix denetimi).
 * Tuzsuz özette IBAN + tutar düşük entropili: depoya erişen biri aday bir "IBAN + tutar" çiftini tek bir SHA-256 ile
 * doğrulayabilirdi. Tuz her transfer için farklı ve rastgele olduğu için önceden hesaplanmış tablo işe yaramaz.
 * Anahtar sırası sabit: CreateTransferRequestSchema.parse çıktısı.
 */
export async function requestDigest(request: CreateTransferRequest, salt: string): Promise<string> {
  const bytes = new TextEncoder().encode(`${salt}:${JSON.stringify(request)}`);
  const hash = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(hash), (b) => b.toString(16).padStart(2, '0')).join('');
}

export function loadUncertainTransfer(): UncertainTransfer | null {
  try {
    const raw = sessionStorage.getItem(STORE);
    if (!raw) return null;
    const value = JSON.parse(raw) as Partial<UncertainTransfer>;
    return typeof value.key === 'string' && typeof value.digest === 'string'
      ? { key: value.key, digest: value.digest }
      : null;
  } catch {
    return null;
  }
}

export function saveUncertainTransfer(value: UncertainTransfer | null): void {
  try {
    if (value) sessionStorage.setItem(STORE, JSON.stringify(value));
    else sessionStorage.removeItem(STORE);
  } catch {
    // depolama kullanılamıyor (gizli mod, kota): bellekteki değerle devam
  }
}

/** Çıkışta ve oturum düşünce: sonraki kullanıcı önceki kullanıcının anahtarını devralmasın. */
export function clearUncertainTransfer(): void {
  saveUncertainTransfer(null);
}
