import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import type { CreateTransferRequest } from '../../domain/transfer';
import { useService } from '../../services/container/useService';
import { isAppError } from '../../services/http/errors';
import { Tokens } from '../../services/tokens';
import { toTransferResult } from '../../services/transfers/transferResult';
import { accountKeys } from '../accounts/queries';

const fingerprint = (request: CreateTransferRequest) => JSON.stringify(request);

/**
 * Bir hata "belirsiz" mi: istek backend'e ulaşıp İŞLENMİŞ olabilir mi?
 * - Ağ hatası / timeout: yanıt gelmedi, backend commit etmiş olabilir.
 * - 5xx (ve 408): gateway hata döndü ama arkadaki servis işlemi bitirmiş olabilir.
 * - Sözleşme hatası: 2xx geldi ama gövde bozuk; transfer büyük ihtimalle yapıldı.
 * Diğer 4xx'ler (403, 409, 422, 429…) KESİN: backend isteği reddetti, para hareket etmedi.
 */
export function isUncertain(error: unknown): boolean {
  if (!isAppError(error)) return true;
  switch (error.kind) {
    case 'network':
    case 'contract':
      return true;
    case 'api':
      return error.status >= 500 || error.status === 408;
  }
}

/**
 * Idempotency key yaşam döngüsü SONUCA bağlı (Gün 5 denetimi):
 * - Anahtar ilk gönderimde üretilir (`crypto.randomUUID()`: tahmin edilemez).
 * - KESİN sonuç (başarılı ya da iş hatası) → anahtar atılır, sonraki gönderim yeni anahtar alır.
 *   Böylece 409 sonrası para gelince aynı içerikle tekrar gönderim, backend'de cache'lenmiş 409'a takılmaz.
 * - BELİRSİZ sonuç (timeout, 5xx) → anahtar KORUNUR, içerik DEĞİŞSE BİLE. Önceki istek işlendiyse backend
 *   aynı anahtar + farklı gövde için 422 IDEMPOTENCY_KEY_REUSED döner: çift transfer olmaz. İşlenmediyse yeni
 *   içerik normal işlenir. (İlk sürümde anahtar içeriğe bağlıydı: belirsiz sonuçtan sonra açıklamayı değiştirmek
 *   yeni anahtar → ikinci transfer demekti.)
 */
export function useIdempotencyKey() {
  const key = useRef<string | null>(null);
  // Sonucu belirsiz kalan isteğin parmak izi. State: onay dialog'u render sırasında buna bakıp uyarı gösteriyor.
  const [uncertain, setUncertain] = useState<string | null>(null);

  return {
    /** Olay yöneticisinde çağrılır (render'da değil). */
    take: (): string => (key.current ??= crypto.randomUUID()),
    /** Önceki sonucu belirsiz bir istek var mı? */
    hasUncertain: uncertain !== null,
    /** Bu istek, sonucu belirsiz kalan istekten FARKLI içerikte mi? (onay dialog'unda uyarı) */
    differsFromUncertain: (request: CreateTransferRequest) =>
      uncertain !== null && uncertain !== fingerprint(request),
    settle: (request: CreateTransferRequest, outcome: 'definitive' | 'uncertain') => {
      if (outcome === 'definitive') {
        key.current = null;
        setUncertain(null);
      } else {
        setUncertain(fingerprint(request));
      }
    },
  };
}

export function useCreateTransfer() {
  const transfers = useService(Tokens.transfers);
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      request,
      idempotencyKey,
    }: {
      request: CreateTransferRequest;
      idempotencyKey: string;
    }) => toTransferResult(transfers.create(request, idempotencyKey)),
    onSuccess: (result) => {
      // Bakiyeler, toplamlar, ekstre değişti: hepsi accountKeys.all altında
      if (result.outcome === 'SUCCESS')
        void queryClient.invalidateQueries({ queryKey: accountKeys.all });
    },
  });
}
