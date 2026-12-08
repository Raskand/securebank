import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import { isAppError, userMessage } from '../../services/http/errors';

type Props = {
  /** Sorgudan gelen hata; `message` verilmezse kullanıcı mesajı buradan üretilir. */
  error?: unknown;
  message?: string;
  /** Örn. "Toplam bakiyeler alınamadı" → "Toplam bakiyeler alınamadı: <detay>" */
  title?: string;
  onRetry?: () => void;
  severity?: 'error' | 'warning';
};

/**
 * Hata durumu (Gün 7 refactor: aynı `Alert` + "Tekrar dene" kalıbı sayfalarda kopyalanmıştı).
 * `Alert` role="alert" verir: ekran okuyucu hatayı hemen okur. Mesaj ProblemDetail'den (`userMessage`),
 * teknik ayrıntı (stack, ham JSON) kullanıcıya gösterilmez.
 */
export function ErrorState({ error, message, title, onRetry, severity = 'error' }: Props) {
  const detail =
    message ?? (isAppError(error) ? userMessage(error) : 'Beklenmeyen bir hata oluştu.');
  return (
    <Alert
      severity={severity}
      action={
        onRetry && (
          <Button color="inherit" size="small" onClick={onRetry}>
            Tekrar dene
          </Button>
        )
      }
    >
      {title ? `${title}: ${detail}` : detail}
    </Alert>
  );
}
