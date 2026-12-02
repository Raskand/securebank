import Typography from '@mui/material/Typography';
import { useParams } from 'react-router';
import { PagePlaceholder } from '../components/PagePlaceholder';
import { maskIban } from '../lib/format';

export function AccountDetailPage() {
  const { iban = '' } = useParams();
  return (
    <PagePlaceholder title="Hesap detayı" plannedFor="3. günde (hesap hareketleri)">
      <Typography sx={{ mt: 1 }}>IBAN: {maskIban(iban)}</Typography>
    </PagePlaceholder>
  );
}
