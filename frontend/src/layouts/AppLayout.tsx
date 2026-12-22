import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Divider from '@mui/material/Divider';
import Drawer from '@mui/material/Drawer';
import IconButton from '@mui/material/IconButton';
import List from '@mui/material/List';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemIcon from '@mui/material/ListItemIcon';
import ListItemText from '@mui/material/ListItemText';
import ListSubheader from '@mui/material/ListSubheader';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import Toolbar from '@mui/material/Toolbar';
import { ChevronDown, LogOut, Menu as MenuIcon, UserRound } from 'lucide-react';
import { useState, type MouseEvent } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router';
import { BrandLogo } from '../shared/ui/BrandLogo';
import { useAuth } from '../features/auth/authContext';
import { navItems } from './navItems';
import { useService } from '../services/container/useService';
import { Tokens } from '../services/tokens';
import { SessionWatcher } from '../shared/system/SessionWatcher';
import { ThemeToggle } from '../shared/ui/ThemeToggle';

const DRAWER_WIDTH = 260;

export function AppLayout() {
  const navigate = useNavigate();
  const { user, logout, hasRole } = useAuth();
  const events = useService(Tokens.events);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [userMenuAnchor, setUserMenuAnchor] = useState<HTMLElement | null>(null);

  const openUserMenu = (e: MouseEvent<HTMLElement>) => setUserMenuAnchor(e.currentTarget);
  const closeUserMenu = () => setUserMenuAnchor(null);

  const handleLogout = async () => {
    closeUserMenu();
    // Gün 15: backend çağrısı (jti kara listeye, refresh cookie silinir) + önbellek temizliği AuthProvider'da.
    // Gün 15 fix: başarısızsa çıkılmış gibi yapılmaz; kullanıcıya söylenir, oturum açık kalır
    try {
      await logout();
    } catch {
      events.emit('notify', {
        severity: 'error',
        message: 'Çıkış tamamlanamadı. Bağlantını kontrol edip tekrar dene.',
      });
      return;
    }
    await navigate('/login', { replace: true });
  };

  const drawerContent = (
    <div className="flex h-full flex-col">
      <Toolbar sx={{ minHeight: { xs: 64 } }} />
      <Divider />
      <List
        component="nav"
        aria-label="Ana menü"
        sx={{ px: 1.5, py: 2 }}
        subheader={
          // Gün 14 (axe "listitem"): ListSubheader varsayılan <li>; liste <nav> olduğu için <li> sahipsiz kalıyordu
          <ListSubheader
            component="div"
            disableSticky
            sx={{
              bgcolor: 'transparent',
              lineHeight: 2,
              px: 1.5,
              fontSize: 11,
              fontWeight: 600,
              letterSpacing: '0.08em',
              textTransform: 'uppercase',
            }}
          >
            Bankacılık
          </ListSubheader>
        }
      >
        {/* Gün 15: Admin menüsü sadece ADMIN'e (gizlemek yetki değil; backend ayrıca 403 döner) */}
        {navItems
          .filter((item) => !item.adminOnly || hasRole('ADMIN'))
          .map(({ to, label, icon: Icon }) => (
            <ListItemButton
              key={to}
              component={NavLink}
              to={to}
              onClick={() => setMobileOpen(false)}
              sx={{
                borderRadius: 2,
                px: 1.5,
                py: 1,
                mb: 0.5,
                color: 'text.secondary',
                '& .MuiListItemIcon-root': { minWidth: 36, color: 'inherit' },
                '&:hover': { color: 'text.primary' },
                // NavLink aktif route'ta aria-current="page" verir; seçili stili buna bağlıyoruz
                '&[aria-current="page"]': {
                  bgcolor: 'rgba(var(--mui-palette-primary-mainChannel) / 0.08)',
                  color: 'primary.main',
                  '& .MuiListItemText-primary': { fontWeight: 600 },
                },
              }}
            >
              <ListItemIcon>
                <Icon size={20} strokeWidth={1.75} aria-hidden />
              </ListItemIcon>
              <ListItemText primary={label} slotProps={{ primary: { sx: { fontSize: 14.5 } } }} />
            </ListItemButton>
          ))}
      </List>
    </div>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <SessionWatcher />
      {/* Gün 18: yazdırırken (dekont) üst bar, menü ve boşluğu basılmaz. displayPrint: MUI'nin kendi stiliyle aynı
          katmanda; Tailwind'in print:hidden'ı MUI'nin display kuralına yenilebiliyor (katmansız CSS önce gelir) */}
      <AppBar position="fixed" sx={{ zIndex: (t) => t.zIndex.drawer + 1, displayPrint: 'none' }}>
        <Toolbar sx={{ minHeight: { xs: 64 }, px: { xs: 2, md: 3 }, gap: 1 }}>
          <IconButton
            color="inherit"
            edge="start"
            aria-label="Menüyü aç"
            onClick={() => setMobileOpen((o) => !o)}
            sx={{ display: { md: 'none' } }}
          >
            <MenuIcon size={22} aria-hidden />
          </IconButton>
          <BrandLogo tone="onDark" />
          <span className="flex-1" />
          <ThemeToggle />
          <button
            type="button"
            aria-label="Kullanıcı menüsü"
            aria-controls={userMenuAnchor ? 'user-menu' : undefined}
            aria-haspopup="menu"
            aria-expanded={userMenuAnchor ? 'true' : 'false'}
            onClick={openUserMenu}
            className="inline-flex items-center gap-2 rounded-full py-1 pr-3 pl-1 text-white transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-white"
          >
            <span className="grid size-8 place-items-center rounded-full bg-white/20">
              <UserRound size={18} aria-hidden />
            </span>
            <span className="hidden text-sm font-medium sm:inline">
              {user?.username ?? 'Hesabım'}
            </span>
            <ChevronDown size={16} aria-hidden className="opacity-80" />
          </button>
          <Menu
            id="user-menu"
            anchorEl={userMenuAnchor}
            open={Boolean(userMenuAnchor)}
            onClose={closeUserMenu}
            anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
            transformOrigin={{ vertical: 'top', horizontal: 'right' }}
            slotProps={{ paper: { sx: { mt: 1, minWidth: 200 } } }}
          >
            <MenuItem disabled>
              <ListItemIcon>
                <UserRound size={18} aria-hidden />
              </ListItemIcon>
              Profil (yakında)
            </MenuItem>
            <MenuItem onClick={() => void handleLogout()}>
              <ListItemIcon>
                <LogOut size={18} aria-hidden />
              </ListItemIcon>
              Çıkış yap
            </MenuItem>
          </Menu>
        </Toolbar>
      </AppBar>

      <Box
        component="aside"
        sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 }, displayPrint: 'none' }}
      >
        {/* Mobil: açılır-kapanır menü */}
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{
            display: { xs: 'block', md: 'none' },
            '& .MuiDrawer-paper': { width: DRAWER_WIDTH },
          }}
        >
          {drawerContent}
        </Drawer>
        {/* Masaüstü: sabit menü */}
        <Drawer
          variant="permanent"
          open
          sx={{
            display: { xs: 'none', md: 'block' },
            '& .MuiDrawer-paper': { width: DRAWER_WIDTH, boxSizing: 'border-box' },
          }}
        >
          {drawerContent}
        </Drawer>
      </Box>

      {/* İçerik alanı: yerleşim Tailwind ile */}
      <main className="min-w-0 flex-1 px-4 py-6 md:px-8 md:py-8 print:p-0">
        <Toolbar sx={{ minHeight: { xs: 64 }, displayPrint: 'none' }} />
        <div className="mx-auto max-w-5xl">
          <Outlet />
        </div>
      </main>
    </Box>
  );
}
