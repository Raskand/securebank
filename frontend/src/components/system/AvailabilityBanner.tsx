import Alert from '@mui/material/Alert';
import { useState } from 'react';
import { useAppEvent } from '../../services/events/useAppEvent';

/** 503 alındığında üstte kalıcı uyarı; servis tekrar yanıt verince kendiliğinden kalkar. */
export function AvailabilityBanner() {
  const [available, setAvailable] = useState(true);
  useAppEvent('api:availability', (e) => {
    setAvailable(e.available);
  });

  if (available) return null;
  return (
    <div className="fixed inset-x-0 top-0 z-[1400]">
      <Alert severity="error" variant="filled" className="rounded-none">
        Bankacılık servisleri şu an yanıt vermiyor. İşlemlerin güvende; birazdan tekrar dene.
      </Alert>
    </div>
  );
}
