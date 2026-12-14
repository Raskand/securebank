import Alert from '@mui/material/Alert';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { isAppError } from '../../services/http/errors';
import { useAppEvent } from '../../services/events/useAppEvent';

/**
 * Üstte kalıcı uyarı bandı, iki durum için:
 * - 503: servis ayakta değil (availabilityInterceptor), servis tekrar yanıt verince kalkar.
 * - Gün 10: ağ yok. Tarayıcı çevrimdışı (`offline` olayı) ya da bir sorgu sunucuya hiç ulaşamadı (NetworkError).
 *   Sonraki başarılı sorguda ya da `online` olayında kalkar.
 *
 * `role="alert"` (MUI Alert): ekran okuyucu bandı göründüğü anda okur.
 */
export function AvailabilityBanner() {
  const queryClient = useQueryClient();
  const [serviceDown, setServiceDown] = useState(false);
  const [networkDown, setNetworkDown] = useState(
    typeof navigator !== 'undefined' && !navigator.onLine,
  );

  useAppEvent('api:availability', (e) => {
    setServiceDown(!e.available);
  });

  useEffect(() => {
    const offline = () => {
      setNetworkDown(true);
    };
    const online = () => {
      setNetworkDown(false);
    };
    window.addEventListener('offline', offline);
    window.addEventListener('online', online);
    const unsubscribe = queryClient.getQueryCache().subscribe((event) => {
      if (event.type !== 'updated') return;
      const { action } = event;
      if (action.type === 'error') {
        if (isAppError(action.error) && action.error.kind === 'network') setNetworkDown(true);
      } else if (action.type === 'success') {
        setNetworkDown(false);
      }
    });
    return () => {
      window.removeEventListener('offline', offline);
      window.removeEventListener('online', online);
      unsubscribe();
    };
  }, [queryClient]);

  if (!serviceDown && !networkDown) return null;
  return (
    <div className="fixed inset-x-0 top-0 z-[1400]">
      <Alert severity={serviceDown ? 'error' : 'warning'} variant="filled" className="rounded-none">
        {serviceDown
          ? 'Bankacılık servisleri şu an yanıt vermiyor. İşlemlerin güvende; birazdan tekrar dene.'
          : 'Sunucuya ulaşılamıyor. İnternet bağlantını kontrol et; bağlantı gelince sayfa kendiliğinden güncellenir.'}
      </Alert>
    </div>
  );
}
