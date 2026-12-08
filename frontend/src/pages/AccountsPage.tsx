import Skeleton from '@mui/material/Skeleton';
import { useSearchParams } from 'react-router';
import type { Account } from '../domain/account';
import { AccountSwitcher } from '../features/accounts/AccountSwitcher';
import { BalanceSummary } from '../features/accounts/BalanceSummary';
import { useAccountSummary, useAccounts } from '../features/accounts/queries';
import { userMessage } from '../services/http/errors';
import { WalletMinimal } from 'lucide-react';
import { EmptyState } from '../shared/ui/EmptyState';
import { ErrorState } from '../shared/ui/ErrorState';
import { PageHeader } from '../shared/ui/PageHeader';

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
      <PageHeader title="Hesaplarım" description="Hesabını seç; bakiyeni gör, para gönder." />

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
        <ErrorState error={accounts.error} onRetry={() => void accounts.refetch()} />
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
          <EmptyState
            icon={WalletMinimal}
            title="Henüz hesabın yok."
            description="Hesap açıldığında burada görünecek."
          />
        ))}
    </section>
  );
}
