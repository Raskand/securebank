import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { useSearchParams } from 'react-router';
import type { Account } from '../domain/account';
import { AccountSwitcher } from '../features/accounts/AccountSwitcher';
import { BalanceSummary } from '../features/accounts/BalanceSummary';
import { useAccountSummary, useAccounts } from '../features/accounts/queries';
import { userMessage } from '../services/http/errors';

/** Varsayılan hesap: URL'de seçili yoksa TRY hesabı, o da yoksa ilk hesap. */
function pickSelected(
  accounts: readonly Account[],
  selectedId: string | null,
): Account | undefined {
  return (
    accounts.find((a) => a.id === selectedId) ??
    accounts.find((a) => a.currency === 'TRY') ??
    accounts[0]
  );
}

export function AccountsPage() {
  const accounts = useAccounts();
  const summary = useAccountSummary();
  // Seçim URL'de (?hesap=<id>): sayfa yenilense de seçili hesap korunur. IBAN değil id taşınır.
  const [params, setParams] = useSearchParams();
  const selected = accounts.isSuccess
    ? pickSelected(accounts.data, params.get('hesap'))
    : undefined;

  return (
    <section className="space-y-6">
      <header>
        <h1 className="text-2xl font-semibold tracking-tight text-fg">Hesaplarım</h1>
        <p className="mt-1 text-fg-muted">Hesabını seç; bakiyeni gör, para gönder.</p>
      </header>

      <section aria-labelledby="toplam-varliklar" className="space-y-3">
        <h2
          id="toplam-varliklar"
          className="text-sm font-semibold tracking-wide text-fg-muted uppercase"
        >
          Toplam varlıklar
        </h2>
        <BalanceSummary
          summary={summary.data}
          loading={summary.isPending}
          error={summary.isError ? userMessage(summary.error) : undefined}
          onRetry={() => void summary.refetch()}
        />
      </section>

      {accounts.isPending && (
        <div className="max-w-2xl" aria-busy="true">
          <Skeleton variant="rounded" height={236} />
        </div>
      )}

      {accounts.isError && (
        <Alert
          severity="error"
          action={
            <Button color="inherit" size="small" onClick={() => void accounts.refetch()}>
              Tekrar dene
            </Button>
          }
        >
          {userMessage(accounts.error)}
        </Alert>
      )}

      {accounts.isSuccess &&
        (selected ? (
          <div className="max-w-2xl">
            <AccountSwitcher
              accounts={accounts.data}
              selected={selected}
              onSelect={(account) => {
                setParams({ hesap: account.id }, { replace: true });
              }}
            />
          </div>
        ) : (
          <p className="text-fg-muted">Henüz hesabın yok.</p>
        ))}
    </section>
  );
}
