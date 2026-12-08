import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';

type Props = {
  icon?: LucideIcon;
  title: string;
  description?: string;
  action?: ReactNode;
};

/** Boş durum: veri YOK (hata değil). "Henüz hesabın yok", "Bu aralıkta işlem yok" gibi. */
export function EmptyState({ icon: Icon, title, description, action }: Props) {
  return (
    <div className="card flex flex-col items-center gap-2 py-10 text-center">
      {Icon && <Icon size={32} className="text-fg-muted" aria-hidden />}
      <p className="font-medium text-fg">{title}</p>
      {description && <p className="text-sm text-fg-muted">{description}</p>}
      {action}
    </div>
  );
}
