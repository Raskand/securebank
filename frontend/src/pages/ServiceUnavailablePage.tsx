import Button from '@mui/material/Button';
import { Link } from 'react-router';
import { StatusPage } from '../shared/ui/StatusPage';

/** Gün 10: 503 / sunucuya ulaşılamıyor. Para güvende mesajı: kullanıcı "transferim kayboldu mu?" diye panik yapmasın. */
export function ServiceUnavailablePage() {
  return (
    <StatusPage
      code="503"
      title="Servis şu an kullanılamıyor"
      description="Bankacılık servislerine ulaşılamıyor. Hesapların ve işlemlerin güvende; birkaç dakika sonra tekrar dene."
      actions={
        <>
          <Button
            variant="contained"
            onClick={() => {
              window.location.reload();
            }}
          >
            Tekrar dene
          </Button>
          <Button variant="outlined" component={Link} to="/accounts">
            Hesaplarıma dön
          </Button>
        </>
      }
    />
  );
}
