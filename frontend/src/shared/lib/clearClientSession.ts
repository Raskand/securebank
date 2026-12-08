import type { QueryClient } from '@tanstack/react-query';
import { clearUncertainTransfer } from '../../features/transfer/pendingTransferStore';

/**
 * Oturum kapanınca (çıkış ya da süre dolması) istemcide kalan kullanıcı verisini TEK noktadan temizler.
 * Yeni bir kalıcı istemci verisi eklenince buraya eklenir; çağıranlar (AppLayout, SessionWatcher) değişmez.
 */
export function clearClientSession(queryClient: QueryClient): void {
  queryClient.clear(); // önceki kullanıcının hesap verisi önbellekte kalmasın
  clearUncertainTransfer(); // belirsiz transfer anahtarı bir sonraki kullanıcıya geçmesin
}
