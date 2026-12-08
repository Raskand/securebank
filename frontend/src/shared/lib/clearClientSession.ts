import type { QueryClient } from '@tanstack/react-query';
import { runSessionCleanups } from './sessionCleanup';

/**
 * Oturum kapanınca (çıkış ya da süre dolması) istemcide kalan kullanıcı verisini TEK noktadan temizler.
 * Feature'lara özel veriler (ör. belirsiz transfer kaydı) `registerSessionCleanup` ile kayıtlı kancalarla silinir.
 */
export function clearClientSession(queryClient: QueryClient): void {
  queryClient.clear(); // önceki kullanıcının hesap verisi önbellekte kalmasın
  runSessionCleanups();
}
