import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import TextField from '@mui/material/TextField';
import { useMutation } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import type { Account } from '../domain/account';
import { IbanSchema } from '../domain/iban';
import { useService } from '../services/container/useService';
import { userMessage } from '../services/http/errors';
import { Tokens } from '../services/tokens';
import { maskIban } from '../shared/lib/format';
import { PageHeader } from '../shared/ui/PageHeader';

const FormSchema = z.object({ iban: IbanSchema });
type Form = z.input<typeof FormSchema>;
type Action = 'freeze' | 'unfreeze';

const STATUS_TEXT: Record<Account['status'], string> = {
  ACTIVE: 'aktif',
  FROZEN: 'donduruldu',
  CLOSED: 'kapalı',
};

/**
 * Gün 15: yönetici ekranı (RoleRoute ADMIN). Hesap dondurma/çözme. Bu ekranın menüde ve route'ta gizlenmesi sadece
 * kullanıcı deneyimi: asıl kontrol backend'de (`@PreAuthorize`), müşteri uca doğrudan istek atsa 403 alır.
 */
export function AdminPage() {
  const admin = useService(Tokens.admin);
  const form = useForm<Form>({ resolver: zodResolver(FormSchema), defaultValues: { iban: '' } });
  const change = useMutation({
    meta: { errorHandling: 'local' },
    mutationFn: ({ iban, action }: { iban: string; action: Action }) =>
      action === 'freeze' ? admin.freeze(iban) : admin.unfreeze(iban),
  });

  const run = (action: Action) =>
    form.handleSubmit((values) => {
      change.mutate({ iban: IbanSchema.parse(values.iban), action });
    });

  return (
    <section className="space-y-6">
      <PageHeader title="Yönetici" description="Hesap dondurma ve dondurmayı kaldırma" />
      <form
        aria-label="Hesap durumu"
        className="card max-w-xl space-y-4"
        noValidate
        onSubmit={(e) => {
          e.preventDefault();
        }}
      >
        <TextField
          label="IBAN"
          fullWidth
          autoComplete="off"
          {...form.register('iban')}
          error={Boolean(form.formState.errors.iban)}
          helperText={form.formState.errors.iban?.message}
        />
        <div className="flex flex-wrap gap-2">
          <Button
            variant="contained"
            color="error"
            disabled={change.isPending}
            onClick={() => void run('freeze')()}
          >
            Dondur
          </Button>
          <Button
            variant="outlined"
            disabled={change.isPending}
            onClick={() => void run('unfreeze')()}
          >
            Dondurmayı kaldır
          </Button>
        </div>
        <div aria-live="polite">
          {change.isSuccess && (
            <Alert severity="success">
              {maskIban(change.data.iban)} hesabı {STATUS_TEXT[change.data.status]}.
            </Alert>
          )}
          {change.isError && <Alert severity="error">{userMessage(change.error)}</Alert>}
        </div>
      </form>
    </section>
  );
}
