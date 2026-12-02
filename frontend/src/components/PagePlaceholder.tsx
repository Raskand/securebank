import type { ReactNode } from 'react';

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
      <h1 className="text-2xl font-semibold text-fg">{title}</h1>
      <div className="card">
        <p className="text-fg-muted">Bu ekran {plannedFor} doldurulacak.</p>
        {children}
      </div>
    </section>
  );
}
