import { ArrowDownLeft, ArrowUpRight, Trophy } from 'lucide-react';
import type { Statement } from '../../domain/statement';
import { amountFor } from '../../domain/transaction';
import { IbanText } from '../../shared/ui/IbanText';
import { MoneyText } from '../../shared/ui/MoneyText';

/**
 * Gelen/giden toplamları ve en yüksek 5 işlem. Hepsini backend hesaplar; burada sadece gösterim.
 * Toplamlar sadece COMPLETED işlemlerden (liste ise bekleyen/başarısızları da gösterir): kullanıcı satırları elle
 * toplarsa fark çıkmasın diye kartta yazıyor (Gün 4 fix denetimi önerisi).
 */
export function StatementTotals({ statement }: { statement: Statement }) {
  return (
    <div className="grid gap-4 lg:grid-cols-3">
      <div className="card">
        <p className="flex items-center gap-1.5 text-sm font-medium text-emerald-700">
          <ArrowDownLeft size={16} aria-hidden /> Gelen
        </p>
        <p className="mt-1 text-2xl font-semibold text-fg">
          <MoneyText money={statement.totalIncoming} data-testid="total-incoming" />
        </p>
        <p className="mt-1 text-xs text-fg-muted">Sadece tamamlanan işlemler</p>
      </div>
      <div className="card">
        <p className="flex items-center gap-1.5 text-sm font-medium text-red-700">
          <ArrowUpRight size={16} aria-hidden /> Giden
        </p>
        <p className="mt-1 text-2xl font-semibold text-fg">
          <MoneyText money={statement.totalOutgoing} data-testid="total-outgoing" />
        </p>
        <p className="mt-1 text-xs text-fg-muted">Sadece tamamlanan işlemler</p>
      </div>
      <section className="card" aria-labelledby="en-yuksek-islemler">
        <h3
          id="en-yuksek-islemler"
          className="flex items-center gap-1.5 text-sm font-medium text-fg-muted"
        >
          <Trophy size={16} aria-hidden /> En yüksek 5 işlem
        </h3>
        {statement.topTransactions.length === 0 ? (
          <p className="mt-2 text-sm text-fg-muted">Bu aralıkta işlem yok.</p>
        ) : (
          <ol className="mt-2 space-y-1 text-sm">
            {statement.topTransactions.map((t) => {
              const incoming = t.toIban === statement.iban;
              return (
                <li key={t.id} className="flex justify-between gap-2">
                  <span className="truncate text-fg-muted">
                    {t.description ?? (
                      <IbanText iban={incoming ? t.fromIban : t.toIban} className="text-xs" />
                    )}
                  </span>
                  <MoneyText
                    money={amountFor(t, statement.iban)}
                    direction={incoming ? 'incoming' : 'outgoing'}
                    className="font-medium"
                  />
                </li>
              );
            })}
          </ol>
        )}
      </section>
    </div>
  );
}
