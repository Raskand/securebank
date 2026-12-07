import { useQuery } from '@tanstack/react-query';
import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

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
