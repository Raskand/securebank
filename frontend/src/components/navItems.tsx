import AccountBalanceWalletIcon from '@mui/icons-material/AccountBalanceWallet';
import AdminPanelSettingsIcon from '@mui/icons-material/AdminPanelSettings';
import SwapHorizIcon from '@mui/icons-material/SwapHoriz';
import type { ReactNode } from 'react';

export type NavItem = {
  label: string;
  to: string;
  icon: ReactNode;
  /** İleride JWT'deki role ile filtrelenecek; yetki kontrolü yine backend'de yapılır. */
  adminOnly?: boolean;
};

export const navItems: NavItem[] = [
  { label: 'Hesaplarım', to: '/accounts', icon: <AccountBalanceWalletIcon /> },
  { label: 'Para Transferi', to: '/transfer', icon: <SwapHorizIcon /> },
  { label: 'Admin', to: '/admin', icon: <AdminPanelSettingsIcon />, adminOnly: true },
];
