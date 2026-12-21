import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import InputAdornment from '@mui/material/InputAdornment';
import Skeleton from '@mui/material/Skeleton';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import { Search } from 'lucide-react';
import { useState } from 'react';
import { ADMIN_SEARCH_MIN, type AdminAccount } from '../domain/admin';
import { StatusChangeDialog } from '../features/admin/StatusChangeDialog';
import {
  useAdminAccountSearch,
  useChangeAccountStatus,
  type StatusAction,
} from '../features/admin/queries';
import { userMessage } from '../services/http/errors';
import { useDebouncedValue } from '../shared/hooks/useDebouncedValue';
import { maskIban } from '../shared/lib/format';
import { statusLabel } from '../shared/lib/status';
import { IbanText } from '../shared/ui/IbanText';
import { PageHeader } from '../shared/ui/PageHeader';
import { StatusChip } from '../shared/ui/StatusChip';

/**
 * Gün 15: yönetici ekranı (RoleRoute ADMIN). Gün 18: IBAN / kullanıcı adıyla arama, sonuç tablosu, onay + gerekçeyle
 * dondurma / açma. Menüde ve route'ta gizlenmesi sadece kullanıcı deneyimi: asıl kontrol backend'de (URL kuralı +
 * `@PreAuthorize`), müşteri uca doğrudan istek atsa 403 alır.
 */
export function AdminPage() {
  const [query, setQuery] = useState('');
  const debounced = useDebouncedValue(query, 300);
  const results = useAdminAccountSearch(debounced);
  const change = useChangeAccountStatus();
  const [target, setTarget] = useState<{ account: AdminAccount; action: StatusAction } | null>(
    null,
  );
  const [done, setDone] = useState<string | null>(null);
  const tooShort = debounced.trim().length < ADMIN_SEARCH_MIN;

  const open = (account: AdminAccount, action: StatusAction) => {
    change.reset();
    setDone(null);
    setTarget({ account, action });
  };

  const confirm = (reason: string) => {
    if (!target || change.isPending) return;
    change.mutate(
      { iban: target.account.iban, action: target.action, reason },
      {
        onSuccess: (account) => {
          setTarget(null);
          setDone(`${maskIban(account.iban)} hesabı: ${statusLabel(account.status)}.`);
        },
      },
    );
  };

  return (
    <section className="space-y-6">
      <PageHeader title="Yönetici" description="Hesap arama, dondurma ve dondurmayı kaldırma" />
      <div className="card space-y-4">
        <TextField
          label="IBAN veya kullanıcı adı"
          fullWidth
          autoComplete="off"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
          }}
          helperText={`En az ${String(ADMIN_SEARCH_MIN)} karakter. IBAN boşluklu yazılabilir.`}
          slotProps={{
            input: {
              startAdornment: (
                <InputAdornment position="start">
                  <Search size={18} aria-hidden />
                </InputAdornment>
              ),
            },
          }}
        />
        <div aria-live="polite">
          {done && (
            <Alert severity="success" onClose={() => setDone(null)}>
              {done}
            </Alert>
          )}
        </div>
        {!tooShort && results.isPending && <Skeleton variant="rounded" height={120} />}
        {results.isError && <Alert severity="error">{userMessage(results.error)}</Alert>}
        {!tooShort && results.isSuccess && results.data.length === 0 && (
          <p className="text-sm text-fg-muted">Sonuç yok.</p>
        )}
        {!tooShort && results.isSuccess && results.data.length > 0 && (
          <TableContainer>
            <Table size="small" aria-label="Arama sonuçları">
              <TableHead>
                <TableRow>
                  <TableCell>IBAN</TableCell>
                  <TableCell>Kullanıcı</TableCell>
                  <TableCell>Para birimi</TableCell>
                  <TableCell>Durum</TableCell>
                  <TableCell align="right">İşlem</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {results.data.map((account) => (
                  <TableRow key={account.id}>
                    <TableCell>
                      <IbanText iban={account.iban} />
                    </TableCell>
                    <TableCell>{account.ownerUsername}</TableCell>
                    <TableCell>{account.currency}</TableCell>
                    <TableCell>
                      <StatusChip status={account.status} />
                    </TableCell>
                    <TableCell align="right">
                      {account.status === 'ACTIVE' && (
                        <Button
                          size="small"
                          color="error"
                          variant="outlined"
                          aria-label={`Dondur: ${maskIban(account.iban)}`}
                          onClick={() => open(account, 'freeze')}
                        >
                          Dondur
                        </Button>
                      )}
                      {account.status === 'FROZEN' && (
                        <Button
                          size="small"
                          variant="outlined"
                          aria-label={`Dondurmayı kaldır: ${maskIban(account.iban)}`}
                          onClick={() => open(account, 'unfreeze')}
                        >
                          Dondurmayı kaldır
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        )}
      </div>
      <StatusChangeDialog
        target={target}
        pending={change.isPending}
        error={change.isError ? userMessage(change.error) : null}
        onConfirm={confirm}
        onCancel={() => setTarget(null)}
      />
    </section>
  );
}
