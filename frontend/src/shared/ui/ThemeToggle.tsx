import IconButton from '@mui/material/IconButton';
import Tooltip from '@mui/material/Tooltip';
import { useColorScheme } from '@mui/material/styles';
import { Moon, Sun } from 'lucide-react';

/**
 * Gün 20: açık/koyu tema geçişi. MUI seçimi localStorage'da tutar; ilk açılışta sistem tercihi. Sayfa açılırken kısa
 * bir açık tema anı olabilir: MUI'nin bunu önleyen satır içi betiği (InitColorSchemeScript) CSP'deki
 * `script-src 'self'` ile çalışmaz; satır içi betiğe izin vermek yerine bu bilinçli olarak kabul edildi.
 */
export function ThemeToggle() {
  const { mode, systemMode, setMode } = useColorScheme();
  if (!mode) return null; // ilk render: tercih henüz okunmadı
  const current = mode === 'system' ? systemMode : mode;
  const next = current === 'dark' ? 'light' : 'dark';
  const label = next === 'dark' ? 'Koyu temaya geç' : 'Açık temaya geç';
  return (
    <Tooltip title={label}>
      <IconButton color="inherit" aria-label={label} onClick={() => setMode(next)}>
        {next === 'dark' ? <Moon size={20} aria-hidden /> : <Sun size={20} aria-hidden />}
      </IconButton>
    </Tooltip>
  );
}
