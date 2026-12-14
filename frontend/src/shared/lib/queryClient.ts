import { QueryClient } from '@tanstack/react-query';
import { isAppError, type AppError } from '../../services/http/errors';

/**
 * TanStack Query'ye hata tipimizi tanıtıyoruz: useQuery().error artık `unknown` değil `AppError`.
 * (Module augmentation: bir kütüphanenin tipini dışarıdan genişletmek.)
 */
declare module '@tanstack/react-query' {
  interface Register {
    defaultError: AppError;
    /** Gün 8: 'local' → hata merkezi bildirime (MutationErrorNotifier) gitmez, bileşen kendisi gösterir. */
    mutationMeta: { errorHandling?: 'local' | 'global' };
  }
}

/** 4xx hatalar tekrar denenmez (yetkisiz, bulunamadı, doğrulama hatası tekrar etse de değişmez). */
function shouldRetry(failureCount: number, error: unknown): boolean {
  if (isAppError(error) && error.kind === 'api' && error.isClientError) return false;
  if (isAppError(error) && error.kind === 'contract') return false;
  return failureCount < 1;
}

/**
 * Her çağrı yeni bir QueryClient üretir: uygulamada bir kez (main.tsx), testlerde her test için
 * ayrı (testler arasında önbellek sızmasın).
 */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: shouldRetry,
        staleTime: 30_000,
        refetchOnWindowFocus: false,
      },
      mutations: {
        // Para transferi gibi mutasyonlar ASLA otomatik tekrar denenmez (çift gönderim riski).
        retry: false,
      },
    },
  });
}
