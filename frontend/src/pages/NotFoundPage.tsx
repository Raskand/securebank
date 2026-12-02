import Button from '@mui/material/Button';
import { Link } from 'react-router';

export function NotFoundPage() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 bg-canvas p-4 text-center">
      <p className="text-6xl font-bold text-primary">404</p>
      <h1 className="text-2xl font-semibold text-fg">Sayfa bulunamadı</h1>
      <p className="text-fg-muted">Aradığın sayfa taşınmış ya da hiç var olmamış olabilir.</p>
      <Button variant="contained" component={Link} to="/accounts">
        Hesaplarıma dön
      </Button>
    </main>
  );
}
