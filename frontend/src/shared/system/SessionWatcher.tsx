import { clearClientSession } from '../lib/clearClientSession';
import { useQueryClient } from '@tanstack/react-query';
import { useService } from '../../services/container/useService';
import { useAppEvent } from '../../services/events/useAppEvent';
import { Tokens } from '../../services/tokens';

/**
 * Oturum düşünce (refresh token da geçersiz) önbelleği temizler ve bildirim gösterir. Girişe yönlendirme Gün 15'ten
 * beri ProtectedRoute'ta (AuthProvider oturumu 'anonymous: expired' yapar).
 */
export function SessionWatcher() {
  const queryClient = useQueryClient();
  const events = useService(Tokens.events);

  useAppEvent('session:expired', () => {
    clearClientSession(queryClient);
    events.emit('notify', {
      severity: 'info',
      message: 'Oturumunuz sona erdi, tekrar giriş yapın.',
    });
    // Gün 15: girişe yönlendirmeyi ProtectedRoute yapar (AuthProvider 'anonymous: expired'a geçer); giriş ekranı
    // kalıcı bir uyarı gösterir ve girişten sonra aynı sayfaya döner. İki yerden navigate yarışırdı.
  });

  return null;
}
