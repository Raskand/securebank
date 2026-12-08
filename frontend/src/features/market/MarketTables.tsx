import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import useMediaQuery from '@mui/material/useMediaQuery';
import { DataGrid, type GridColDef } from '@mui/x-data-grid';
import { trTR } from '@mui/x-data-grid/locales';
import { useState } from 'react';
import { compareDecimal } from '../../domain/decimal';
import type { Instrument, InstrumentKind, Stock } from '../../domain/market';
import { formatDecimal, formatPercent, formatVolume, TREND_CLASS, trendOf } from './format';

const KIND_LABEL = {
  INDEX: 'Endeks',
  COMMODITY: 'Emtia',
  CRYPTO: 'Kripto',
} as const satisfies Record<InstrumentKind, string>;

/**
 * Sayılar string olduğu için DataGrid'in varsayılan sıralaması ALFABETİK olur: "9.870.000.000" > "14.820.000.000",
 * "-0.48" > "-1.25" hatalı çıkar. Bu yüzden sayısal sütunlara BigInt tabanlı `compareDecimal` verilir.
 */
const decimalCol = { sortComparator: (a: string, b: string) => compareDecimal(a, b) } as const;

const changeColumn = <T extends { changePct: string }>(): GridColDef<T> => ({
  field: 'changePct',
  headerName: 'Değişim',
  type: 'string',
  width: 120,
  align: 'right',
  headerAlign: 'right',
  ...decimalCol,
  renderCell: ({ row }) => (
    <span className={`font-semibold tabular-nums ${TREND_CLASS[trendOf(row.changePct)]}`}>
      {formatPercent(row.changePct)}
    </span>
  ),
});

const instrumentColumns: GridColDef<Instrument>[] = [
  { field: 'name', headerName: 'Ad', flex: 1, minWidth: 150 },
  {
    field: 'kind',
    headerName: 'Tür',
    width: 110,
    valueFormatter: (value: InstrumentKind) => KIND_LABEL[value],
  },
  {
    field: 'last',
    headerName: 'Son',
    width: 150,
    align: 'right',
    headerAlign: 'right',
    ...decimalCol,
    renderCell: ({ row }) => (
      <span className="tabular-nums">
        {formatDecimal(row.last, 2)} <span className="text-xs text-fg-muted">{row.unit}</span>
      </span>
    ),
  },
  changeColumn<Instrument>(),
];

const stockColumns: GridColDef<Stock>[] = [
  {
    field: 'symbol',
    headerName: 'Sembol',
    width: 100,
    renderCell: ({ value }) => <span className="font-mono font-semibold">{String(value)}</span>,
  },
  { field: 'name', headerName: 'Şirket', flex: 1, minWidth: 180 },
  {
    field: 'last',
    headerName: 'Son (₺)',
    width: 120,
    align: 'right',
    headerAlign: 'right',
    ...decimalCol,
    valueFormatter: (value: string) => formatDecimal(value, 2),
  },
  changeColumn<Stock>(),
  {
    field: 'volume',
    headerName: 'Hacim',
    width: 130,
    align: 'right',
    headerAlign: 'right',
    ...decimalCol,
    valueFormatter: (value: string) => formatVolume(value),
  },
];

const gridProps = {
  localeText: trTR.components.MuiDataGrid.defaultProps.localeText,
  hideFooter: true,
  disableRowSelectionOnClick: true,
  disableColumnMenu: true,
  disableVirtualization: true, // 6–12 satır: sanallaştırma gereksiz, jsdom testlerinde de tüm satırlar render olur
  autoHeight: true,
  sx: { border: 0 },
} as const;

type Props = { instruments: readonly Instrument[]; mostActive: readonly Stock[] };

/** İki sekme: piyasa verileri ve en çok işlem gören hisseler. Her iki tablo da sütun başlığına tıklayarak sıralanır. */
export default function MarketTables({ instruments, mostActive }: Props) {
  const [tab, setTab] = useState<'instruments' | 'stocks'>('stocks');
  // Dar ekranda en önemli sütunlar (sembol, fiyat, değişim) sığsın: şirket adı, hacim ve tür gizlenir
  const narrow = !useMediaQuery('(min-width: 640px)');
  const stockVisibility = { name: !narrow, volume: !narrow };
  const instrumentVisibility = { kind: !narrow };
  return (
    <div className="card p-0">
      <Tabs
        value={tab}
        onChange={(_, v: 'instruments' | 'stocks') => setTab(v)}
        aria-label="Piyasa tabloları"
        sx={{ px: 2, borderBottom: 1, borderColor: 'divider' }}
      >
        <Tab
          value="stocks"
          label="En çok işlem görenler"
          id="tab-stocks"
          aria-controls="panel-stocks"
        />
        <Tab
          value="instruments"
          label="Piyasa verileri"
          id="tab-instruments"
          aria-controls="panel-instruments"
        />
      </Tabs>
      {tab === 'stocks' ? (
        <div role="tabpanel" id="panel-stocks" aria-labelledby="tab-stocks">
          <DataGrid
            rows={mostActive}
            columns={stockColumns}
            getRowId={(r) => r.symbol}
            initialState={{ sorting: { sortModel: [{ field: 'volume', sort: 'desc' }] } }}
            columnVisibilityModel={stockVisibility}
            aria-label="En çok işlem gören şirketler"
            {...gridProps}
          />
        </div>
      ) : (
        <div role="tabpanel" id="panel-instruments" aria-labelledby="tab-instruments">
          <DataGrid
            rows={instruments}
            columns={instrumentColumns}
            columnVisibilityModel={instrumentVisibility}
            getRowId={(r) => r.symbol}
            aria-label="Piyasa verileri"
            {...gridProps}
          />
        </div>
      )}
    </div>
  );
}
