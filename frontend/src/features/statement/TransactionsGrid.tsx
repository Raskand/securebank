import { DataGrid, type GridColDef } from '@mui/x-data-grid';
import { useMemo } from 'react';
import { trTR } from '@mui/x-data-grid/locales';
import { ArrowDownLeft, ArrowUpRight } from 'lucide-react';
import type { Transaction, TransactionStatus } from '../../domain/transaction';
import { formatMoney } from '../../domain/money';
import { maskIban } from '../../lib/format';

const dateTime = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

const STATUS_LABEL = {
  PENDING: 'Bekliyor',
  COMPLETED: 'Tamamlandı',
  FAILED: 'Başarısız',
} as const satisfies Record<TransactionStatus, string>;

type Props = { iban: string; transactions: readonly Transaction[]; loading: boolean };

/**
 * İşlem listesi (MUI X DataGrid). Yön, hesabın alıcı mı gönderen mi olduğuna göre: gelen yeşil "+", giden kırmızı "−".
 * İşaret METİN olarak eklenir; tutarla aritmetik yapılmaz. Karşı taraf IBAN'ı maskeli.
 */
export function TransactionsGrid({ iban, transactions, loading }: Props) {
  // Sütun tanımları sabit referans: MUI X her render'da yeni dizi görünce iç durumunu yeniden kurar
  const columns = useMemo<GridColDef<Transaction>[]>(
    () => [
      {
        field: 'createdAt',
        headerName: 'Tarih',
        width: 170,
        valueFormatter: (value: string) => dateTime.format(new Date(value)),
      },
      { field: 'description', headerName: 'Açıklama', flex: 1, minWidth: 140 },
      {
        field: 'counterparty',
        headerName: 'Karşı hesap',
        width: 260,
        sortable: false,
        valueGetter: (_value, row) => maskIban(row.toIban === iban ? row.fromIban : row.toIban),
        renderCell: ({ value }) => <span className="font-mono text-xs">{String(value)}</span>,
      },
      {
        field: 'amount',
        headerName: 'Tutar',
        width: 170,
        align: 'right',
        headerAlign: 'right',
        sortable: false,
        renderCell: ({ row }) => {
          const incoming = row.toIban === iban;
          const Icon = incoming ? ArrowDownLeft : ArrowUpRight;
          return (
            <span
              className={`inline-flex items-center gap-1 font-semibold tabular-nums ${incoming ? 'text-emerald-700' : 'text-red-700'}`}
              aria-label={`${incoming ? 'Gelen' : 'Giden'} ${formatMoney(row.amount)}`}
            >
              <Icon size={14} aria-hidden />
              {incoming ? '+' : '−'}
              {formatMoney(row.amount)}
            </span>
          );
        },
      },
      {
        field: 'status',
        headerName: 'Durum',
        width: 120,
        valueFormatter: (value: TransactionStatus) => STATUS_LABEL[value],
      },
    ],
    [iban],
  );

  return (
    <div className="card p-0">
      <DataGrid
        rows={transactions}
        columns={columns}
        loading={loading}
        localeText={trTR.components.MuiDataGrid.defaultProps.localeText}
        initialState={{ pagination: { paginationModel: { pageSize: 10 } } }}
        pageSizeOptions={[10, 25, 50]}
        disableRowSelectionOnClick
        disableColumnMenu
        // Küçük sayfalar: sanallaştırma gereksiz; jsdom testlerinde de tüm satırlar render olur
        disableVirtualization
        autoHeight
        sx={{ border: 0 }}
        aria-label="Hesap hareketleri"
      />
    </div>
  );
}
