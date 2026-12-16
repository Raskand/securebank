import InputAdornment from '@mui/material/InputAdornment';
import TextField from '@mui/material/TextField';
import useMediaQuery from '@mui/material/useMediaQuery';
import { DataGrid, type GridColDef, type GridSortDirection } from '@mui/x-data-grid';
import { trTR } from '@mui/x-data-grid/locales';
import { Search } from 'lucide-react';
import { useDeferredValue, useMemo, useState } from 'react';
import { compareDecimal } from '../../domain/decimal';
import type { Stock } from '../../domain/market';
import {
  formatDecimal,
  formatPercent,
  formatSigned,
  formatVolume,
  TREND_CLASS,
  trendOf,
} from './format';
import { Sparkline } from './Sparkline';

/**
 * Sayılar string olduğu için DataGrid'in varsayılan sıralaması ALFABETİK olur: "9.50" > "10.00", "-0.48" > "-1.25"
 * hatalı çıkar. Sayısal sütunlara BigInt tabanlı `compareDecimal` verilir (number'a çevirmeden).
 */
const decimalSort = {
  sortComparator: (a: string | null, b: string | null) => compareDecimal(a ?? '0', b ?? '0'),
} as const;
const SORTING_ORDER: GridSortDirection[] = ['desc', 'asc'];
const PAGE_SIZE_OPTIONS = [25, 50, 100];

/** Türkçe büyük/küçük harf duyarsız arama: "ş" ↔ "Ş", "i" ↔ "İ" */
const fold = (text: string) => text.toLocaleLowerCase('tr');

const columns: GridColDef<Stock>[] = [
  {
    field: 'symbol',
    headerName: 'Sembol',
    width: 96,
    renderCell: ({ value }) => <span className="font-mono font-semibold">{String(value)}</span>,
  },
  { field: 'name', headerName: 'Şirket', flex: 1, minWidth: 170 },
  {
    field: 'price',
    headerName: 'Son (₺)',
    width: 110,
    align: 'right',
    headerAlign: 'right',
    ...decimalSort,
    valueFormatter: (value: string) => formatDecimal(value, 2),
  },
  {
    field: 'change',
    headerName: 'Fark (₺)',
    width: 100,
    align: 'right',
    headerAlign: 'right',
    ...decimalSort,
    renderCell: ({ row }) => (
      <span className={`tabular-nums ${TREND_CLASS[trendOf(row.change)]}`}>
        {formatSigned(row.change, 2)}
      </span>
    ),
  },
  {
    field: 'changePct',
    headerName: 'Değişim',
    width: 104,
    align: 'right',
    headerAlign: 'right',
    ...decimalSort,
    renderCell: ({ row }) => (
      <span className={`font-semibold tabular-nums ${TREND_CLASS[trendOf(row.changePct)]}`}>
        {formatPercent(row.changePct)}
      </span>
    ),
  },
  {
    field: 'volume',
    headerName: 'Hacim (lot)',
    width: 112,
    align: 'right',
    headerAlign: 'right',
    ...decimalSort,
    valueFormatter: (value: string | null) => formatVolume(value),
  },
  {
    field: 'history',
    headerName: '30 gün',
    width: 150,
    sortable: false,
    // Hücre içeriği dekoratif; anlamı "Değişim" sütunu taşıyor. Trend: 30 günün ilk ve son kapanışı
    renderCell: ({ row }) => {
      const first = row.history[0];
      const last = row.history.at(-1);
      const trend =
        first && last ? trendOf(String(compareDecimal(last, first))) : ('flat' as const);
      return (
        <div className="flex h-full items-center">
          <Sparkline values={row.history} trend={trend} width={130} height={32} />
        </div>
      );
    },
  },
];

type Props = { stocks: readonly Stock[] };

/**
 * BIST 100 tablosu: tüm veri bir kerede geliyor (100 satır), sıralama/arama/sayfalama TARAYICIDA. Sunucu tarafı
 * sayfalama (Gün 11) burada gereksiz: liste sabit ve küçük, her sıralamada istek atmak daha yavaş olurdu.
 */
export function StockTable({ stocks }: Props) {
  const [query, setQuery] = useState('');
  // Yazarken tablo her tuşta yeniden filtrelenmesin: React, filtrelemeyi acil olmayan güncelleme olarak erteler
  const deferredQuery = useDeferredValue(query);
  const narrow = !useMediaQuery('(min-width: 768px)');
  const rows = useMemo(() => {
    const q = fold(deferredQuery.trim());
    return q === ''
      ? stocks
      : stocks.filter((s) => fold(s.symbol).includes(q) || fold(s.name).includes(q));
  }, [stocks, deferredQuery]);

  return (
    <div className="card space-y-3 p-0">
      <div className="px-4 pt-4">
        <TextField
          size="small"
          label="Hisse ara"
          placeholder="Sembol ya da şirket"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
          }}
          slotProps={{
            input: {
              startAdornment: (
                <InputAdornment position="start">
                  <Search size={16} aria-hidden />
                </InputAdornment>
              ),
            },
          }}
        />
      </div>
      <DataGrid
        rows={rows}
        columns={columns}
        getRowId={(r) => r.symbol}
        localeText={trTR.components.MuiDataGrid.defaultProps.localeText}
        initialState={{ pagination: { paginationModel: { pageSize: 25, page: 0 } } }}
        pageSizeOptions={PAGE_SIZE_OPTIONS}
        sortingOrder={SORTING_ORDER}
        // Dar ekranda en önemli sütunlar (sembol, fiyat, değişim) sığsın
        columnVisibilityModel={{
          name: !narrow,
          change: !narrow,
          volume: !narrow,
          history: !narrow,
        }}
        rowHeight={48}
        disableRowSelectionOnClick
        disableColumnMenu
        disableVirtualization
        autoHeight
        sx={{ border: 0 }}
        aria-label="BIST 100 hisseleri"
      />
    </div>
  );
}
