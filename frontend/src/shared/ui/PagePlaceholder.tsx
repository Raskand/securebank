import type { ReactNode } from 'react';
import { PageHeader } from './PageHeader';

type Props = {
  title: string;
  /** Bu ekranın hangi gün doldurulacağı: iskelette yol haritası işlevi görür. */
  plannedFor: string;
  children?: ReactNode;
};

/** Henüz içi doldurulmamış ekranlar için ortak iskelet (Tailwind). */
export function PagePlaceholder({ title, plannedFor, children }: Props) {
  return (
    <section className="space-y-4">
      <PageHeader title={title} />
      <div className="card">
        <p className="text-fg-muted">Bu ekran {plannedFor} doldurulacak.</p>
        {children}
      </div>
    </section>
  );
}
