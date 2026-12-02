import AccountBalanceIcon from '@mui/icons-material/AccountBalance';
import Box from '@mui/material/Box';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { Outlet } from 'react-router';

/** Giriş / kayıt ekranları: menüsüz, ortalanmış kart. */
export function AuthLayout() {
  return (
    <Box
      component="main"
      sx={{
        minHeight: '100vh',
        display: 'grid',
        placeItems: 'center',
        p: 2,
        bgcolor: 'background.default',
      }}
    >
      <Paper sx={{ p: 4, width: '100%', maxWidth: 420 }}>
        <Stack
          direction="row"
          spacing={1}
          sx={{ alignItems: 'center', mb: 3, color: 'primary.main' }}
        >
          <AccountBalanceIcon aria-hidden />
          <Typography variant="h6" component="div" sx={{ fontWeight: 700 }}>
            SecureBank
          </Typography>
        </Stack>
        <Outlet />
      </Paper>
    </Box>
  );
}
