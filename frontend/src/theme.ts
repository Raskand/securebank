import { createTheme } from '@mui/material/styles';
import { trTR } from '@mui/material/locale';

/**
 * SecureBank kurumsal teması.
 * - primary: lacivert (güven), secondary: petrol yeşili (onay / başarı vurgusu)
 * - Tailwind renkleri de buradan gelir (cssVariables)
 * - createTheme'in 2. argümanı trTR: MUI bileşenlerinin iç metinlerini
 *   (Pagination, TablePagination "Sayfa başına satır" vb.) Türkçeleştirir.
 */
export const theme = createTheme(
  {
    /**
     * cssVariables: MUI renkleri --mui-palette-primary-main gibi CSS değişkenleri olarak da üretir.
     * Tailwind (styles/index.css → @theme) bu değişkenleri kullanır: renklerin tek kaynağı burası.
     */
    cssVariables: true,
    palette: {
      mode: 'light',
      primary: { main: '#0B3D63', light: '#3A6A92', dark: '#062A45', contrastText: '#FFFFFF' },
      secondary: { main: '#00897B', contrastText: '#FFFFFF' },
      success: { main: '#2E7D32' },
      warning: { main: '#ED6C02' },
      error: { main: '#C62828' },
      background: { default: '#F4F6F8', paper: '#FFFFFF' },
    },
    shape: { borderRadius: 8 },
    typography: {
      fontFamily: [
        '"Inter Variable"',
        'Inter',
        '-apple-system',
        'BlinkMacSystemFont',
        '"Segoe UI"',
        'Roboto',
        '"Helvetica Neue"',
        'Arial',
        'sans-serif',
      ].join(','),
      fontWeightMedium: 500,
      h1: { fontSize: '1.75rem', fontWeight: 600, letterSpacing: '-0.02em' },
      h2: { fontSize: '1.5rem', fontWeight: 600 },
      button: { textTransform: 'none', fontWeight: 600 },
    },
    components: {
      MuiAppBar: { defaultProps: { elevation: 0 } },
      MuiButton: { defaultProps: { disableElevation: true } },
      MuiPaper: { defaultProps: { variant: 'outlined' } },
      // Açılır menüler sayfanın üstünde "yüzmeli": kenarlık yerine gölge
      MuiPopover: {
        defaultProps: { slotProps: { paper: { variant: 'elevation', elevation: 6 } } },
      },
    },
  },
  trTR,
);
