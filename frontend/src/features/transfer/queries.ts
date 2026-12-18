import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { Currency, DecimalString } from '../../domain/money';
import type { OtpCode } from '../../domain/transfer';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';
import { accountKeys } from '../accounts/queries';

export const transferKeys = {
  all: ['transfers'] as const,
  detail: (id: string) => [...transferKeys.all, id] as const,
};

export function useTransfer(id: string) {
  const transfers = useService(Tokens.transfers);
  return useQuery({
    queryKey: transferKeys.detail(id),
    queryFn: ({ signal }) => transfers.getById(id, signal),
  });
}

/** Gün 17: SMS koduyla onay. Başarıda bakiyeler değişti; transfer önbelleği yeni durumla güncellenir. */
export function useConfirmTransfer(id: string) {
  const transfers = useService(Tokens.transfers);
  const queryClient = useQueryClient();
  return useMutation({
    meta: { errorHandling: 'local' }, // sonucu OTP ekranı kendisi gösteriyor
    mutationFn: (code: OtpCode) => transfers.confirm(id, code),
    onSuccess: (transfer) => {
      queryClient.setQueryData(transferKeys.detail(id), transfer);
      void queryClient.invalidateQueries({ queryKey: accountKeys.all });
    },
  });
}

/** Gün 17: yeni kod (süre dolunca "Tekrar başlat"). Yanıttaki kalan süre/hak önbelleğe yazılır. */
export function useResendOtp(id: string) {
  const transfers = useService(Tokens.transfers);
  const queryClient = useQueryClient();
  return useMutation({
    meta: { errorHandling: 'local' },
    mutationFn: () => transfers.resendOtp(id),
    onSuccess: (transfer) => queryClient.setQueryData(transferKeys.detail(id), transfer),
  });
}

/**
 * Gün 17: döviz önizlemesi. Kur ve karşı tutar backend'den (kurla çarpma önyüzde yapılmaz). Tutar yazılırken her
 * tuşta istek gitmesin diye çağıran debounce'lu değeri verir; aynı anahtar 30 sn taze (backend 5 dk önbellekte tutuyor).
 */
export function useFxQuote(from?: Currency, to?: Currency, amount?: DecimalString) {
  const fx = useService(Tokens.fx);
  return useQuery({
    queryKey: ['fx', 'quote', from, to, amount ?? null] as const,
    queryFn: ({ signal }) => {
      if (!from || !to) throw new Error('para birimi yok');
      return fx.quote(from, to, amount, signal);
    },
    enabled: !!from && !!to && from !== to,
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
}
