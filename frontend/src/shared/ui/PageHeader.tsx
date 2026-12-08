import Button from '@mui/material/Button';
import { ArrowLeft } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';

type Props = {
  title: string;
  description?: string;
  /** Sağdaki eylemler (ör. "Para gönder"). */
  actions?: ReactNode;
  back?: { to: string; label: string };
};

/** Sayfa başlığı: her sayfada tek `h1` (ekran okuyucuda başlık gezintisi ve sayfa yapısı için). */
export function PageHeader({ title, description, actions, back }: Props) {
  return (
    <header className="space-y-2">
      {back && (
        <Button
          component={Link}
          to={back.to}
          startIcon={<ArrowLeft size={18} aria-hidden />}
          size="small"
          sx={{ ml: -1 }}
        >
          {back.label}
        </Button>
      )}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-fg">{title}</h1>
          {description && <p className="mt-1 text-fg-muted">{description}</p>}
        </div>
        {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
      </div>
    </header>
  );
}
