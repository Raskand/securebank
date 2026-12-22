import {
  DataGrid,
  type GridColDef,
  type GridPaginationModel,
  type GridSortDirection,
  type GridSortModel,
} from '@mui/x-data-grid';
import useMediaQuery from '@mui/material/useMediaQuery';
import type { Theme } from '@mui/material/styles';
import { useMemo } from 'react';
import { trTR } from '@mui/x-data-grid/locales';
import { ArrowDownLeft, ArrowUpRight } from 'lucide-react';
import {
  amountFor,
  type Transaction,
  type TransactionPage,
  type TransactionStatus,
} from '../../domain/transaction';
import { maskIban } from '../../shared/lib/format';
import { MoneyText } from '../../shared/ui/MoneyText';
import { statusLabel } from '../../shared/lib/status';
import { StatusChip } from '../../shared/ui/StatusChip';

const PAGE_SIZE_OPTIONS = [10, 25, 50];
const SORTING_ORDER: GridSortDirection[] = ['desc', 'asc'];

const dateTime = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});
// Gün 20: dar ekranda kısa tarih ("07.12.2026")
const dateShort = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

type Props = {
  iban: string;
  page: TransactionPage | undefined;
  loading: boolean;
  paginationModel: GridPaginationModel;
  onPaginationModelChange: (model: GridPaginationModel) => void;
  sortModel: GridSortModel;
  onSortModelChange: (model: GridSortModel) => void;
};

/**
 * İşlem listesi (MUI X DataGrid). Yön, hesabın alıcı mı gönderen mi olduğuna göre: gelen yeşil "+", giden kırmızı "−".
 * İşaret METİN olarak eklenir; tutarla aritmetik yapılmaz. Karşı taraf IBAN'ı maskeli.
 *
 * Gün 11: sayfalama ve sıralama SUNUCUDA (`paginationMode="server"`, `sortingMode="server"`). Grid sadece elindeki
 * sayfayı bilir; 10.000 işlemlik bir hesapta hepsini indirip tarayıcıda sıralamak yerine backend `Pageable` ile tek
 * sayfayı döner. Toplam satır sayısı (`rowCount`) yanıttaki `totalElements`.
 */
export function TransactionsGrid({
  iban,
  page,
  loading,
  paginationModel,
  onPaginationModelChange,
  sortModel,
  onSortModelChange,
}: Props) {
  // Gün 20 (Gün 20 denetimi): 375 px'te Tutar sütunu ekran dışında kalıyordu. Dar ekranda karşı hesap ve durum
  // gizlenir, tarih kısa yazılır: tarih, açıklama, tutar ilk bakışta görünür.
  const narrow = useMediaQuery((theme: Theme) => theme.breakpoints.down('sm'));
  // Sütun tanımları sabit referans: MUI X her render'da yeni dizi görünce iç durumunu yeniden kurar
  const columns = useMemo<GridColDef<Transaction>[]>(
    () => [
      {
        field: 'createdAt',
        headerName: 'Tarih',
        width: narrow ? 92 : 170,
        valueFormatter: (value: string) => (narrow ? dateShort : dateTime).format(new Date(value)),
      },
      {
        field: 'description',
        headerName: 'Açıklama',
        flex: 1,
        minWidth: narrow ? 90 : 140,
        // Gün 20 (Gün 19 fix denetimi): dar ekranda Durum sütunu gizli; tamamlanmamış işlemin durumu açıklamanın altında
        renderCell: ({ row }) =>
          narrow && row.status !== 'COMPLETED' ? (
            <span className="flex flex-col items-start gap-1 py-1 leading-tight">
              <span>{row.description}</span>
              <StatusChip status={row.status} />
            </span>
          ) : (
            row.description
          ),
      },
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
        width: narrow ? 130 : 170,
        align: 'right',
        headerAlign: 'right',
        // Gün 11: sunucu tutarı NUMERIC olarak sıralar (tarayıcıda string sıralamada "10.00" < "9.00" olurdu)
        renderCell: ({ row }) => {
          const incoming = row.toIban === iban;
          const Icon = incoming ? ArrowDownLeft : ArrowUpRight;
          return (
            // Tamamlanmamış (iptal, başarısız, onay bekleyen) işlemin tutarı çizili: para hareket etmedi
            <span
              className={`inline-flex items-center gap-1 font-semibold ${row.status === 'COMPLETED' ? '' : 'line-through opacity-70'}`}
            >
              <Icon size={14} aria-hidden className={incoming ? 'text-success' : 'text-error'} />
              <MoneyText
                money={amountFor(row, iban)}
                direction={incoming ? 'incoming' : 'outgoing'}
              />
            </span>
          );
        },
      },
      {
        field: 'status',
        headerName: 'Durum',
        width: 120,
        valueFormatter: (value: TransactionStatus) => statusLabel(value),
        renderCell: ({ row }) => <StatusChip status={row.status} />,
      },
    ],
    [iban, narrow],
  );

  return (
    <div className="card p-0">
      <DataGrid
        rows={page?.content ?? []}
        columns={columns}
        columnVisibilityModel={narrow ? { counterparty: false, status: false } : {}}
        loading={loading}
        localeText={trTR.components.MuiDataGrid.defaultProps.localeText}
        paginationMode="server"
        sortingMode="server"
        rowCount={page?.totalElements ?? 0}
        paginationModel={paginationModel}
        onPaginationModelChange={onPaginationModelChange}
        sortModel={sortModel}
        onSortModelChange={onSortModelChange}
        // Gün 12 (Gün 11 denetimi): "sıralamasız" üçüncü durum yok; ok işareti kaybolup veri yine tarihe göre
        // gelmesin (ekrandaki ile sunucudaki sıra hep aynı)
        sortingOrder={SORTING_ORDER}
        pageSizeOptions={PAGE_SIZE_OPTIONS}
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
