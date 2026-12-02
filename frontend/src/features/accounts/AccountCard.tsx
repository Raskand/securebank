import Chip, { type ChipProps } from '@mui/material/Chip';
import { Link } from 'react-router';
import type { Account, AccountStatus } from '../../domain/account';
import { formatMoney } from '../../domain/money';
import { maskIban } from '../../lib/format';

/**
 * `satisfies Record<AccountStatus, ...>`: backend'e yeni bir durum eklenip şemaya yazılırsa
 * bu tablo eksik kalır ve DERLEME HATASI verir (Java'daki exhaustive switch'in TS karşılığı).
 */
const STATUS_VIEW = {
  ACTIVE: { label: 'Aktif', color: 'success' },
  FROZEN: { label: 'Bloke', color: 'warning' },
  CLOSED: { label: 'Kapalı', color: 'default' },
} as const satisfies Record<AccountStatus, { label: string; color: ChipProps['color'] }>;

type Props = { account: Account };

export function AccountCard({ account }: Props) {
  const status = STATUS_VIEW[account.status];

  return (
    <Link
      to={`/accounts/${account.iban}`}
      className="card block transition-shadow hover:shadow-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
    >
      <div className="flex items-start justify-between gap-2">
        <span className="text-sm font-medium text-fg-muted">{account.currency} hesabı</span>
        <Chip size="small" label={status.label} color={status.color} />
      </div>
      <p className="mt-3 text-2xl font-semibold tracking-tight text-primary tabular-nums">
        {formatMoney(account.balance)}
      </p>
      <p className="mt-1 font-mono text-sm text-fg-muted">{maskIban(account.iban)}</p>
    </Link>
  );
}
