import { QueryClient } from '@tanstack/react-query';

/**
 * Tek QueryClient örneği (uygulama ömrü boyunca bir tane olmalı).
 * - retry: 1 → hatalı istek bir kez yeniden denenir; 4xx'lerde ileride kapatılacak.
 * - staleTime: 30 sn → bakiye gibi veriler sekme değişiminde hemen yeniden çekilmez.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 30_000,
      refetchOnWindowFocus: false,
    },
    mutations: {
      // Para transferi gibi mutasyonlar ASLA otomatik tekrar denenmemeli (çift gönderim riski).
      retry: 0,
    },
  },
});
