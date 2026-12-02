import Button from '@mui/material/Button';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { Link } from 'react-router';

export function NotFoundPage() {
  return (
    <Stack
      component="main"
      spacing={2}
      sx={{ minHeight: '100vh', alignItems: 'center', justifyContent: 'center', p: 2 }}
    >
      <Typography variant="h1" component="h1">
        Sayfa bulunamadı
      </Typography>
      <Typography color="text.secondary">
        Aradığın sayfa taşınmış ya da hiç var olmamış olabilir.
      </Typography>
      <Button variant="contained" component={Link} to="/accounts">
        Hesaplarıma dön
      </Button>
    </Stack>
  );
}
