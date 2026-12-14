import Skeleton from '@mui/material/Skeleton';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import type { Iban } from '../../domain/iban';
import { ErrorState } from '../../shared/ui/ErrorState';
import { MoneyText } from '../../shared/ui/MoneyText';
import { useMonthlySummary } from '../accounts/queries';

/** Bu ay (Türkiye saatine göre), YYYY-MM. */
function currentMonth(now: Date = new Date()): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Istanbul',
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(now);
  const part = (type: string) => parts.find((p) => p.type === type)?.value ?? '';
  return `${part('year')}-${part('month')}`;
}

/**
 * Gün 12: aylık özet sekmesi. Rakamlar backend'deki `sp_monthly_statement` procedure'ünden (sadece COMPLETED işlemler);
 * önyüz toplama yapmaz.
 */
export function MonthlySummaryPanel({ iban }: { iban: Iban }) {
  const [month, setMonth] = useState(currentMonth);
  const valid = /^\d{4}-(0[1-9]|1[0-2])$/.test(month);
  const summary = useMonthlySummary(iban, month, valid);

  return (
    <div className="space-y-4">
      <TextField
        type="month"
        size="small"
        label="Ay"
        value={month}
        onChange={(e) => {
          setMonth(e.target.value);
        }}
        slotProps={{ inputLabel: { shrink: true } }}
        error={!valid}
        helperText={valid ? ' ' : 'Geçerli bir ay seç'}
      />
      {summary.isError && (
        <ErrorState
          error={summary.error}
          title="Aylık özet alınamadı"
          onRetry={() => void summary.refetch()}
        />
      )}
      {summary.isPending && valid && <Skeleton variant="rounded" height={96} />}
      {summary.data && (
        <dl
          className={`grid gap-4 sm:grid-cols-3 ${summary.isPlaceholderData ? 'opacity-50' : ''}`}
          aria-busy={summary.isPlaceholderData}
          aria-label={`${summary.data.month} aylık özet`}
        >
          <div className="card">
            <dt className="text-xs font-medium text-fg-muted">Gelen</dt>
            <dd className="text-xl font-semibold text-emerald-700">
              <MoneyText money={summary.data.totalIncoming} direction="incoming" />
            </dd>
          </div>
          <div className="card">
            <dt className="text-xs font-medium text-fg-muted">Giden</dt>
            <dd className="text-xl font-semibold text-red-700">
              <MoneyText money={summary.data.totalOutgoing} direction="outgoing" />
            </dd>
          </div>
          <div className="card">
            <dt className="text-xs font-medium text-fg-muted">Gerçekleşen işlem</dt>
            <dd className="text-xl font-semibold text-fg">{summary.data.transactionCount}</dd>
          </div>
        </dl>
      )}
    </div>
  );
}
