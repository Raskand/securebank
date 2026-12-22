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
    /**
     * Gün 20: açık/koyu tema. colorSchemeSelector 'class': <html class="dark"> ile seçilir; CSS değişkenleri
     * (--mui-palette-*) şemaya göre değişir, Tailwind renkleri de onlardan geldiği için ikisi birlikte döner.
     * Seçim MUI tarafından localStorage'da (mui-mode) tutulur; varsayılan sistem tercihi.
     */
    cssVariables: { colorSchemeSelector: 'class' },
    colorSchemes: {
      light: {
        palette: {
          primary: { main: '#0B3D63', light: '#3A6A92', dark: '#062A45', contrastText: '#FFFFFF' },
          secondary: { main: '#00897B', contrastText: '#FFFFFF' },
          success: { main: '#2E7D32' },
          warning: { main: '#ED6C02' },
          error: { main: '#C62828' },
          background: { default: '#F4F6F8', paper: '#FFFFFF' },
        },
      },
      // Koyu: zemin lacivert-gri, vurgu renkleri koyu zeminde WCAG AA kontrastı için açıldı
      dark: {
        palette: {
          primary: { main: '#8CC1EE', light: '#B5D8F5', dark: '#5B9BD5', contrastText: '#06243B' },
          secondary: { main: '#4DB6AC', contrastText: '#062A27' },
          success: { main: '#66BB6A' },
          warning: { main: '#FFA726' },
          error: { main: '#EF5350' },
          background: { default: '#0D1620', paper: '#15212D' },
        },
      },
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
      // Üst bar her iki temada koyu lacivert, üstündeki beyaz metin/simgeler okunur kalır
      MuiAppBar: {
        defaultProps: { elevation: 0, enableColorOnDark: true },
        styleOverrides: {
          root: ({ theme }) => ({
            ...theme.applyStyles('dark', { backgroundColor: '#0E2A40', color: '#FFFFFF' }),
          }),
        },
      },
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
