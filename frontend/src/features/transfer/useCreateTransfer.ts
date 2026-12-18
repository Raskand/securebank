import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import type { CreateTransferRequest } from '../../domain/transfer';
import { useService } from '../../services/container/useService';
import { isAppError } from '../../services/http/errors';
import { Tokens } from '../../services/tokens';
import { toTransferResult } from '../../services/transfers/transferResult';
import { accountKeys } from '../accounts/queries';
import {
  loadUncertainTransfer,
  saveUncertainTransfer,
  type UncertainTransfer,
} from './pendingTransferStore';

/**
 * Bir hata "belirsiz" mi: istek backend'e ulaşıp İŞLENMİŞ olabilir mi?
 * - Ağ hatası / timeout: yanıt gelmedi, backend commit etmiş olabilir.
 * - 5xx (ve 408): gateway hata döndü ama arkadaki servis işlemi bitirmiş olabilir.
 * - Sözleşme hatası: 2xx geldi ama gövde bozuk; transfer büyük ihtimalle yapıldı.
 * Diğer 4xx'ler (403, 409, 422…) KESİN: backend isteği reddetti, para hareket etmedi. 429 ayrı: istek işlenmedi ama
 * anahtar ATILMAZ (önceki belirsiz bir isteğin tekrarı olabilir; bkz. TransferPage).
 * Gün 17 fix: 409 IDEMPOTENCY_IN_PROGRESS belirsiz.
 */
export function isUncertain(error: unknown): boolean {
  if (!isAppError(error)) return true;
  switch (error.kind) {
    case 'network':
    case 'contract':
      return true;
    case 'api':
      // Gün 17 fix: 409 IDEMPOTENCY_IN_PROGRESS = ilk istek hâlâ işleniyor ya da sonucu Redis'e yazılamadı; para
      // çıkmış olabilir. Kesin sayılıp anahtar atılırsa sonraki gönderim yeni anahtarla gider: çift transfer.
      return (
        error.status >= 500 ||
        error.status === 408 ||
        error.problem.code === 'IDEMPOTENCY_IN_PROGRESS'
      );
  }
}

/**
 * Idempotency key yaşam döngüsü SONUCA bağlı (Gün 5 denetimi):
 * - Anahtar ilk gönderimde üretilir (`crypto.randomUUID()`: tahmin edilemez).
 * - KESİN sonuç (başarılı ya da iş hatası) → anahtar atılır, sonraki gönderim yeni anahtar alır.
 *   Böylece 409 sonrası para gelince aynı içerikle tekrar gönderim, backend'de cache'lenmiş 409'a takılmaz.
 * - BELİRSİZ sonuç (timeout, 5xx) → anahtar KORUNUR, içerik DEĞİŞSE BİLE. Önceki istek işlendiyse backend
 *   aynı anahtar + farklı gövde için 422 IDEMPOTENCY_KEY_REUSED döner: çift transfer olmaz.
 * - Belirsiz kayıt sessionStorage'da (`pendingTransferStore`): sayfadan çıkıp dönünce kaybolmaz (Gün 5 fix denetimi).
 *   Kayıtta istek değil, isteğin SHA-256 özeti var; çıkışta/oturum düşünce silinir (Gün 6 denetimi).
 */
export function useIdempotencyKey() {
  // İlk render'da sessionStorage'dan: önceki ziyaretten belirsiz kalan istek varsa anahtar devralınır
  const [uncertain, setUncertain] = useState<UncertainTransfer | null>(loadUncertainTransfer);
  const key = useRef<string | null>(uncertain?.key ?? null);

  return {
    /** Olay yöneticisinde çağrılır (render'da değil). */
    take: (): string => (key.current ??= crypto.randomUUID()),
    /** Belirsiz kayıt varsa onun anahtarı: yeni isteğin özeti AYNI tuzla hesaplanınca karşılaştırılabilir. */
    uncertainSalt: uncertain?.key ?? null,
    /** Bu istek (aynı tuzla özeti), sonucu belirsiz kalan istekten FARKLI mı? (onay dialog'unda uyarı) */
    differsFromUncertain: (digest: string | null) =>
      // Özetlerden biri yoksa karşılaştırılamaz: güvenli taraf "farklı" saymak (uyarı göster)
      uncertain !== null &&
      (uncertain.digest === null || digest === null || uncertain.digest !== digest),
    /**
     * Kesin sonuç: kayıt silinir, sonraki gönderim yeni anahtar alır.
     * Belirsiz sonuç: anahtar HER ZAMAN korunur (Gün 7 fix denetimi). Önceki sürümde özet hesaplanamazsa
     * (`digest` undefined) kayıt kesin sonuç gibi siliniyordu: sonraki gönderim YENİ anahtarla gider, ilk istek
     * işlendiyse çift transfer olurdu (fail-open). Özet yoksa `null` yazılır: onay dialog'u her isteği "farklı"
     * sayıp uyarır, ama aynı anahtar gider ve backend çift transferi engeller (fail-closed).
     */
    settle: (outcome: 'definitive' | 'uncertain', digest: string | null = null) => {
      if (outcome === 'definitive') {
        key.current = null;
        setUncertain(null);
        saveUncertainTransfer(null);
        return;
      }
      const value = { key: key.current ?? crypto.randomUUID(), digest };
      key.current = value.key;
      setUncertain(value);
      saveUncertainTransfer(value);
    },
  };
}

export function useCreateTransfer() {
  const transfers = useService(Tokens.transfers);
  const queryClient = useQueryClient();
  return useMutation({
    // Gün 8: sonucu (başarısız/belirsiz) transfer ekranı kendisi gösteriyor; merkezi bildirim tekrar etmesin
    meta: { errorHandling: 'local' },
    mutationFn: ({
      request,
      idempotencyKey,
    }: {
      request: CreateTransferRequest;
      idempotencyKey: string;
    }) => toTransferResult(transfers.create(request, idempotencyKey)),
    onSuccess: (result, { request }) => {
      // Bakiyeler, toplamlar, ekstre değişti: hepsi accountKeys.all altında
      if (result.outcome === 'SUCCESS')
        void queryClient.invalidateQueries({ queryKey: accountKeys.all });
      // Gün 12 denetimi: limit başka bir cihazdan tükendiyse çubuk eski kalmasın
      if (result.outcome === 'FAILED' && result.reason === 'DAILY_LIMIT_EXCEEDED')
        void queryClient.invalidateQueries({ queryKey: accountKeys.limits(request.fromIban) });
    },
  });
}
