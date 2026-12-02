import Typography from '@mui/material/Typography';
import { useParams } from 'react-router';
import { PagePlaceholder } from '../components/PagePlaceholder';

export function TransferOtpPage() {
  const { id } = useParams();
  return (
    <PagePlaceholder title="Transfer onayı (OTP)" plannedFor="17. günde (Redis OTP)">
      <Typography sx={{ mt: 1 }}>Transfer no: {id}</Typography>
    </PagePlaceholder>
  );
}
