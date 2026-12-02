import AccountBalanceIcon from '@mui/icons-material/AccountBalance';
import AccountCircleIcon from '@mui/icons-material/AccountCircle';
import MenuIcon from '@mui/icons-material/Menu';
import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Divider from '@mui/material/Divider';
import Drawer from '@mui/material/Drawer';
import IconButton from '@mui/material/IconButton';
import List from '@mui/material/List';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemIcon from '@mui/material/ListItemIcon';
import ListItemText from '@mui/material/ListItemText';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import Toolbar from '@mui/material/Toolbar';
import { useQueryClient } from '@tanstack/react-query';
import { useState, type MouseEvent } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router';
import { navItems } from '../components/navItems';
import { SessionWatcher } from '../components/system/SessionWatcher';
import { useService } from '../services/container/useService';
import { Tokens } from '../services/tokens';

const DRAWER_WIDTH = 240;

export function AppLayout() {
  const navigate = useNavigate();
  const auth = useService(Tokens.auth);
  const queryClient = useQueryClient();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [userMenuAnchor, setUserMenuAnchor] = useState<HTMLElement | null>(null);

  const openUserMenu = (e: MouseEvent<HTMLElement>) => setUserMenuAnchor(e.currentTarget);
  const closeUserMenu = () => setUserMenuAnchor(null);

  const handleLogout = async () => {
    closeUserMenu();
    try {
      await auth.logout(); // token bellekten silinir (sunucu hata verse bile)
    } catch {
      // Sunucu tarafı çıkış başarısız olsa da istemcide oturum kapandı; kullanıcıyı bekletme.
      // (Önceden burada catch yoktu: hata unhandled rejection olarak konsola düşüyordu.)
    }
    queryClient.clear(); // önceki kullanıcının hesap verisi önbellekte kalmasın
    await navigate('/login', { replace: true });
  };

  const drawerContent = (
    <Box>
      <Toolbar />
      <Divider />
      <List component="nav" aria-label="Ana menü">
        {navItems.map((item) => (
          <ListItemButton
            key={item.to}
            component={NavLink}
            to={item.to}
            onClick={() => setMobileOpen(false)}
            // NavLink aktif route'ta aria-current="page" verir; MUI'nin seçili stilini buna bağlıyoruz
            sx={{ '&[aria-current="page"]': { bgcolor: 'action.selected', fontWeight: 600 } }}
          >
            <ListItemIcon>{item.icon}</ListItemIcon>
            <ListItemText primary={item.label} />
          </ListItemButton>
        ))}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <SessionWatcher />
      <AppBar position="fixed" sx={{ zIndex: (t) => t.zIndex.drawer + 1 }}>
        <Toolbar>
          <IconButton
            color="inherit"
            edge="start"
            aria-label="Menüyü aç"
            onClick={() => setMobileOpen((o) => !o)}
            sx={{ mr: 1, display: { md: 'none' } }}
          >
            <MenuIcon />
          </IconButton>
          <AccountBalanceIcon sx={{ mr: 1 }} aria-hidden />
          <span className="flex-1 text-lg font-bold">SecureBank</span>
          <IconButton
            color="inherit"
            aria-label="Kullanıcı menüsü"
            aria-controls={userMenuAnchor ? 'user-menu' : undefined}
            aria-haspopup="true"
            onClick={openUserMenu}
          >
            <AccountCircleIcon />
          </IconButton>
          <Menu
            id="user-menu"
            anchorEl={userMenuAnchor}
            open={Boolean(userMenuAnchor)}
            onClose={closeUserMenu}
            anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
            transformOrigin={{ vertical: 'top', horizontal: 'right' }}
          >
            <MenuItem disabled>Profil (yakında)</MenuItem>
            <MenuItem onClick={() => void handleLogout()}>Çıkış yap</MenuItem>
          </Menu>
        </Toolbar>
      </AppBar>

      <Box component="aside" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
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
      <main className="min-w-0 flex-1 p-4 md:p-6">
        <Toolbar />
        <Outlet />
      </main>
    </Box>
  );
}
