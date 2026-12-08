import { useQuery } from '@tanstack/react-query';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

export const marketKeys = {
  all: ['markets'] as const,
  overview: () => [...marketKeys.all, 'overview'] as const,
};

/** Piyasa özeti. Kurlar değişir: 60 sn'de bir tazelenir, sekme arka plandayken tazelenmez (TanStack varsayılanı). */
export function useMarketOverview() {
  const markets = useService(Tokens.markets);
  return useQuery({
    queryKey: marketKeys.overview(),
    queryFn: ({ signal }) => markets.getOverview(signal),
    staleTime: 30_000,
    refetchInterval: 60_000,
  });
}
