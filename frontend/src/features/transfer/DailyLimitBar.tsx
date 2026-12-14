import LinearProgress from '@mui/material/LinearProgress';
import type { AccountLimits } from '../../domain/account';
import { toMinorUnits } from '../../domain/decimal';
import { MoneyText } from '../../shared/ui/MoneyText';

/**
 * Gün 12: günlük limit göstergesi. Yüzde, kuruş (BigInt) üzerinden hesaplanır; tutarlar number'a çevrilmez.
 * Yüzde sadece görsel (çubuğun uzunluğu): gösterilen rakamlar backend'in string tutarları.
 */
export function DailyLimitBar({ limits }: { limits: AccountLimits }) {
  const used = toMinorUnits(limits.usedToday.amount) ?? 0n;
  const limit = toMinorUnits(limits.dailyLimit.amount) ?? 0n;
  const percent = limit > 0n ? Number((used * 100n) / limit) : 100;
  const exhausted = (toMinorUnits(limits.remainingToday.amount) ?? 0n) === 0n;

  return (
    <div className="space-y-1" data-testid="daily-limit">
      <div className="flex justify-between text-xs text-fg-muted">
        <span id="gunluk-limit-etiket">Günlük transfer limiti</span>
        <span>
          Kalan: <MoneyText money={limits.remainingToday} /> /{' '}
          <MoneyText money={limits.dailyLimit} />
        </span>
      </div>
      <LinearProgress
        variant="determinate"
        value={Math.min(percent, 100)}
        color={exhausted ? 'error' : percent >= 80 ? 'warning' : 'primary'}
        aria-labelledby="gunluk-limit-etiket"
        aria-valuetext={`Bugün ${limits.usedToday.amount} ${limits.usedToday.currency} kullanıldı, ${limits.remainingToday.amount} ${limits.remainingToday.currency} kaldı`}
      />
      {exhausted && (
        <p className="text-xs text-red-700" role="status">
          Bugünkü transfer limitin doldu; yarın yeniden kullanılabilir.
        </p>
      )}
    </div>
  );
}
