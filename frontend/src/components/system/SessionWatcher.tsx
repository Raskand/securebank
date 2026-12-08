import { clearClientSession } from '../../lib/clearClientSession';
import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { useService } from '../../services/container/useService';
import { useAppEvent } from '../../services/events/useAppEvent';
import { Tokens } from '../../services/tokens';

/**
 * Oturum düşünce (refresh token da geçersiz) önbelleği temizleyip login'e gönderir.
 * Router içinde olmalı (useNavigate); bu yüzden AppProviders'ta değil AppLayout'ta.
 */
export function SessionWatcher() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const events = useService(Tokens.events);

  useAppEvent('session:expired', () => {
    clearClientSession(queryClient);
    events.emit('notify', { severity: 'info', message: 'Oturumun sona erdi, tekrar giriş yap.' });
    void navigate('/login', { replace: true });
  });

  return null;
}
