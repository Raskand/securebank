import Button from '@mui/material/Button';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { BrandLogo } from './BrandLogo';

type Props = {
  code: string;
  title: string;
  description: string;
  /** Varsayılan: "Hesaplarıma dön". */
  actions?: ReactNode;
};

/**
 * Gün 10: tam sayfa durum ekranı (404, 403, 503, beklenmeyen hata). Layout dışında: layout'un kendisi çökmüş ya da
 * kullanıcı hiç girememiş olabilir. Her ekranda tek `h1`.
 */
export function StatusPage({ code, title, description, actions }: Props) {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 bg-canvas p-4 text-center">
      <BrandLogo />
      <p className="mt-4 text-6xl font-bold tracking-tight text-primary">{code}</p>
      <h1 className="text-2xl font-semibold text-fg">{title}</h1>
      <p className="max-w-md text-fg-muted">{description}</p>
      <div className="flex flex-wrap justify-center gap-2">
        {actions ?? (
          <Button variant="contained" component={Link} to="/accounts">
            Hesaplarıma dön
          </Button>
        )}
      </div>
    </main>
  );
}
