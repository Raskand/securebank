import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import CircularProgress from '@mui/material/CircularProgress';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogContentText from '@mui/material/DialogContentText';
import DialogTitle from '@mui/material/DialogTitle';
import TextField from '@mui/material/TextField';
import { useForm } from 'react-hook-form';
import {
  AccountStatusChangeSchema,
  type AccountStatusChange,
  type AdminAccount,
} from '../../domain/admin';
import { maskIban } from '../../shared/lib/format';
import type { StatusAction } from './queries';

type Props = {
  target: { account: AdminAccount; action: StatusAction } | null;
  pending: boolean;
  error: string | null;
  onConfirm: (reason: string) => void;
  onCancel: () => void;
};

const TEXT = {
  freeze: {
    title: 'Hesabı dondur',
    body: 'Dondurulan hesaptan ve hesaba transfer yapılamaz. Müşteri hesabını “Bloke” olarak görür.',
    confirm: 'Dondur',
  },
  unfreeze: {
    title: 'Dondurmayı kaldır',
    body: 'Hesap yeniden aktif olur; transfer yapılabilir.',
    confirm: 'Dondurmayı kaldır',
  },
} as const satisfies Record<StatusAction, { title: string; body: string; confirm: string }>;

/**
 * Gün 18: geri dönüşü müşteriyi doğrudan etkileyen işlem: onay + gerekçe (backend denetim kaydına yazar). Gönderim
 * sürerken kapatılamaz. Dialog her açılışta yeniden kurulur (key), önceki gerekçe kalmaz.
 */
export function StatusChangeDialog({ target, pending, error, onConfirm, onCancel }: Props) {
  return (
    <Dialog
      open={target !== null}
      onClose={pending ? undefined : onCancel}
      aria-labelledby="durum-degisikligi-baslik"
      fullWidth
      maxWidth="xs"
    >
      {target && (
        <StatusChangeForm
          key={`${target.account.iban}:${target.action}`}
          target={target}
          pending={pending}
          error={error}
          onConfirm={onConfirm}
          onCancel={onCancel}
        />
      )}
    </Dialog>
  );
}

function StatusChangeForm({
  target,
  pending,
  error,
  onConfirm,
  onCancel,
}: Omit<Props, 'target'> & { target: NonNullable<Props['target']> }) {
  const text = TEXT[target.action];
  const form = useForm<AccountStatusChange>({
    resolver: zodResolver(AccountStatusChangeSchema),
    defaultValues: { reason: '' },
  });
  const submit = form.handleSubmit((values) => {
    onConfirm(values.reason);
  });

  return (
    <form
      noValidate
      aria-label={text.title}
      onSubmit={(e) => {
        void submit(e);
      }}
    >
      <DialogTitle id="durum-degisikligi-baslik">{text.title}</DialogTitle>
      <DialogContent className="space-y-4">
        <DialogContentText>
          <span className="font-mono">{maskIban(target.account.iban)}</span> (
          {target.account.ownerUsername}). {text.body}
        </DialogContentText>
        <TextField
          label="Gerekçe"
          required
          fullWidth
          multiline
          minRows={2}
          autoFocus
          slotProps={{ htmlInput: { maxLength: 200 } }}
          {...form.register('reason')}
          error={Boolean(form.formState.errors.reason)}
          helperText={
            form.formState.errors.reason?.message ?? 'Denetim kaydına yazılır (5–200 karakter).'
          }
        />
        {error && <Alert severity="error">{error}</Alert>}
      </DialogContent>
      <DialogActions>
        <Button onClick={onCancel} disabled={pending}>
          Vazgeç
        </Button>
        <Button
          type="submit"
          variant="contained"
          color={target.action === 'freeze' ? 'error' : 'primary'}
          disabled={pending}
          aria-busy={pending}
          startIcon={
            pending ? <CircularProgress size={16} color="inherit" aria-hidden /> : undefined
          }
        >
          {text.confirm}
        </Button>
      </DialogActions>
    </form>
  );
}
