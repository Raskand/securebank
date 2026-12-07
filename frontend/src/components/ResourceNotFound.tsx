import Button from '@mui/material/Button';
import { SearchX } from 'lucide-react';
import { Link } from 'react-router';

/** Uygulama içi 404 (layout korunur): olmayan hesap, transfer vb. */
export function ResourceNotFound({
  title,
  backTo,
  backLabel,
}: {
  title: string;
  backTo: string;
  backLabel: string;
}) {
  return (
    <section className="card flex flex-col items-center gap-3 py-12 text-center">
      <SearchX size={40} className="text-fg-muted" aria-hidden />
      <p className="text-sm font-semibold text-fg-muted">404</p>
      <h1 className="text-2xl font-semibold text-fg">{title}</h1>
      <Button variant="outlined" component={Link} to={backTo}>
        {backLabel}
      </Button>
    </section>
  );
}
