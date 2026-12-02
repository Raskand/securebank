import Alert from '@mui/material/Alert';
import Snackbar from '@mui/material/Snackbar';
import { useState } from 'react';
import type { AppEventMap } from '../../services/events/EventBus';
import { useAppEvent } from '../../services/events/useAppEvent';

type Notification = AppEventMap['notify'] & { key: number };

/**
 * Uygulama genelindeki bildirimler (maistro-ui'deki notify() + snackbar karşılığı).
 * 'notify' ve 'api:forbidden' olaylarını dinler; sırayla tek tek gösterir.
 */
export function NotificationCenter() {
  const [queue, setQueue] = useState<Notification[]>([]);
  const current = queue[0];

  const push = (n: AppEventMap['notify']) => {
    setQueue((q) => [...q, { ...n, key: Date.now() + Math.random() }]);
  };

  useAppEvent('notify', push);
  useAppEvent('api:forbidden', ({ message }) => {
    push({ severity: 'warning', message });
  });

  const close = () => {
    setQueue((q) => q.slice(1));
  };

  return (
    <Snackbar
      key={current?.key}
      open={current !== undefined}
      autoHideDuration={5000}
      onClose={(_, reason) => {
        if (reason !== 'clickaway') close();
      }}
      anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
    >
      {current ? (
        <Alert severity={current.severity} variant="filled" onClose={close} className="w-full">
          {current.message}
        </Alert>
      ) : undefined}
    </Snackbar>
  );
}
