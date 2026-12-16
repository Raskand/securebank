import { ArrowLeftRight, ShieldCheck, WalletCards, type LucideIcon } from 'lucide-react';

export type NavItem = {
  label: string;
  to: string;
  icon: LucideIcon;
  /** Gün 15: sadece ADMIN'e gösterilir (AppLayout); yetki kontrolü yine backend'de yapılır. */
  adminOnly?: boolean;
};

export const navItems: NavItem[] = [
  { label: 'Hesaplarım', to: '/accounts', icon: WalletCards },
  { label: 'Para Transferi', to: '/transfer', icon: ArrowLeftRight },
  { label: 'Admin', to: '/admin', icon: ShieldCheck, adminOnly: true },
];
