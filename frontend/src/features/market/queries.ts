import { useQuery } from '@tanstack/react-query';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

export const marketKeys = {
  all: ['markets'] as const,
  fx: () => [...marketKeys.all, 'fx'] as const,
  stocks: () => [...marketKeys.all, 'stocks'] as const,
};

/**
 * Backend veriyi saatte bir topluyor: dakikalık yoklama gereksiz. 5 dk'da bir tazelenir (yeni saatin verisi en geç
 * 5 dk sonra ekranda), sekme arka plandayken tazelenmez (TanStack varsayılanı). Backend de `max-age=60` veriyor.
 */
const MARKET_QUERY = { staleTime: 60_000, refetchInterval: 5 * 60_000 } as const;

export function useFxBoard() {
  const markets = useService(Tokens.markets);
  return useQuery({
    queryKey: marketKeys.fx(),
    queryFn: ({ signal }) => markets.getFx(signal),
    ...MARKET_QUERY,
  });
}

export function useStockBoard() {
  const markets = useService(Tokens.markets);
  return useQuery({
    queryKey: marketKeys.stocks(),
    queryFn: ({ signal }) => markets.getStocks(signal),
    ...MARKET_QUERY,
  });
}
