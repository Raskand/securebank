import { use, useMemo } from 'react';
import { ServiceContainerContext } from './context';
import type { Token } from './token';

/**
 * Bileşenden servis çekmek için:
 *   const accounts = useService(Tokens.accounts); // tipi: AccountService
 */
export function useService<T>(token: Token<T>): T {
  const container = use(ServiceContainerContext);
  if (!container) {
    throw new Error('useService, ServiceContainerProvider içinde kullanılmalı.');
  }
  return useMemo(() => container.resolve(token), [container, token]);
}
