import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useRef } from 'react';
import type { CreateTransferRequest } from '../../domain/transfer';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';
import { toTransferResult } from '../../services/transfers/transferResult';
import { accountKeys } from '../accounts/queries';

/**
 * Idempotency key, gönderilen İÇERİĞE bağlı:
 * - Aynı içerik tekrar gönderilirse (ağ hatası sonrası "Tekrar dene", çift tıklama) AYNI anahtar: backend ikinci kez para göndermez.
 * - Kullanıcı tutarı/alıcıyı değiştirip tekrar gönderirse YENİ anahtar: yoksa backend aynı anahtar + farklı gövde için
 *   422 IDEMPOTENCY_KEY_REUSED döner (Gün 2).
 * Anahtar `crypto.randomUUID()`: tahmin edilemez (başkasının anahtarını tahmin edip yanıtını almak mümkün olmasın).
 */
export function useIdempotencyKey() {
  const last = useRef<{ fingerprint: string; key: string } | null>(null);
  return (request: CreateTransferRequest): string => {
    const fingerprint = JSON.stringify(request);
    if (last.current?.fingerprint !== fingerprint) {
      last.current = { fingerprint, key: crypto.randomUUID() };
    }
    return last.current.key;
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
