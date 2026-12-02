import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import type { ReactNode } from 'react';

type Props = {
  title: string;
  /** Bu ekranın hangi gün doldurulacağı: iskelette yol haritası işlevi görür. */
  plannedFor: string;
  children?: ReactNode;
};

/** Henüz içi doldurulmamış ekranlar için ortak iskelet. */
export function PagePlaceholder({ title, plannedFor, children }: Props) {
  return (
    <Stack spacing={2}>
      <Typography variant="h1" component="h1">
        {title}
      </Typography>
      <Paper sx={{ p: 3 }}>
        <Typography color="text.secondary">Bu ekran {plannedFor} doldurulacak.</Typography>
        {children}
      </Paper>
    </Stack>
  );
}
