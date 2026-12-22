import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import CircularProgress from '@mui/material/CircularProgress';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import type { FxQuote } from '../../domain/fx';
import type { CreateTransferRequest } from '../../domain/transfer';
import { formatRate } from '../../shared/lib/format';
import { IbanText } from '../../shared/ui/IbanText';
import { MoneyText } from '../../shared/ui/MoneyText';

type Props = {
  request: CreateTransferRequest | null;
  pending: boolean;
  /** Sonucu belirsiz bir önceki istek var ve bu istek ondan farklı içerikte. */
  uncertainWarning?: boolean;
  /** Gün 18: dövizli transfer: onaylanan kur ve alıcı hesaba geçecek tutar. */
  fx?: FxQuote | undefined;
  onConfirm: () => void;
  onCancel: () => void;
};

/** Son kontrol: kullanıcı neyi onayladığını görür. Gönderim sürerken kapatılamaz ve düğmeler kilitli. */
export function TransferConfirmDialog({
  request,
  pending,
  uncertainWarning = false,
  fx,
  onConfirm,
  onCancel,
}: Props) {
  return (
    <Dialog
      open={request !== null}
      onClose={pending ? undefined : onCancel}
      aria-labelledby="transfer-onay-baslik"
      fullWidth
      maxWidth="xs"
    >
      <DialogTitle id="transfer-onay-baslik">Transferi onayla</DialogTitle>
      {request && (
        <DialogContent>
          {uncertainWarning && (
            <Alert severity="warning" className="mb-4">
              Önceki transferin sonucu doğrulanamadı ve bu istek farklı bilgiler içeriyor. Aynı
              işlem anahtarıyla gönderilecek: önceki transfer işlendiyse bu istek reddedilir, çift
              transfer olmaz.
            </Alert>
          )}
          <dl
            className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 gap-y-2 text-sm"
            aria-label="Transfer özeti"
          >
            <dt className="text-fg-muted">Gönderen</dt>
            <dd>
              <IbanText iban={request.fromIban} />
            </dd>
            <dt className="text-fg-muted">Alıcı</dt>
            <dd>
              <IbanText iban={request.toIban} />
            </dd>
            <dt className="text-fg-muted">Tutar</dt>
            <dd className="text-lg font-semibold">
              <MoneyText money={request.amount} />
            </dd>
            {fx?.converted && (
              <>
                <dt className="text-fg-muted">Kur</dt>
                <dd>
                  1 {fx.from} = {formatRate(fx.rate)} {fx.to}
                </dd>
                <dt className="text-fg-muted">Hesaba geçecek</dt>
                <dd className="font-semibold">
                  <MoneyText money={fx.converted} />
                </dd>
              </>
            )}
            {request.description && (
              <>
                <dt className="text-fg-muted">Açıklama</dt>
                <dd>{request.description}</dd>
              </>
            )}
          </dl>
        </DialogContent>
      )}
      <DialogActions>
        <Button onClick={onCancel} disabled={pending}>
          Vazgeç
        </Button>
        <Button
          variant="contained"
          onClick={onConfirm}
          disabled={pending}
          aria-busy={pending}
          startIcon={
            pending ? <CircularProgress size={16} color="inherit" aria-hidden /> : undefined
          }
        >
          {pending ? 'Gönderiliyor…' : uncertainWarning ? 'Yine de gönder' : 'Onayla'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
