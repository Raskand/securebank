import Typography from '@mui/material/Typography';
import { useParams } from 'react-router';
import { PagePlaceholder } from '../components/PagePlaceholder';

export function TransferReceiptPage() {
  const { id } = useParams();
  return (
    <PagePlaceholder title="Dekont" plannedFor="5. günde">
      <Typography sx={{ mt: 1 }}>Transfer no: {id}</Typography>
    </PagePlaceholder>
  );
}
