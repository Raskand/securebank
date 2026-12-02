import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { AccountCard } from '../features/accounts/AccountCard';
import { useAccounts } from '../features/accounts/queries';
import { userMessage } from '../services/http/errors';

export function AccountsPage() {
  const accounts = useAccounts();

  return (
    <section className="space-y-4">
      <h1 className="text-2xl font-semibold text-fg">Hesaplarım</h1>

      {accounts.isPending && (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-busy="true">
          {[1, 2, 3].map((i) => (
            <Skeleton key={i} variant="rounded" height={124} />
          ))}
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
        (accounts.data.length === 0 ? (
          <p className="text-fg-muted">Henüz hesabın yok.</p>
        ) : (
          <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {accounts.data.map((account) => (
              <li key={account.id}>
                <AccountCard account={account} />
              </li>
            ))}
          </ul>
        ))}
    </section>
  );
}
