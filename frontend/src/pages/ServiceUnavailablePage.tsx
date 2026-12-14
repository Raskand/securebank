import Button from '@mui/material/Button';
import { useQueryClient } from '@tanstack/react-query';
import { Link, useLocation, useNavigate } from 'react-router';
import { z } from 'zod';
import { StatusPage } from '../shared/ui/StatusPage';

/** Yönlendiren sayfanın adresi (state dışarıdan gelir: doğrula; sadece uygulama içi yol). */
const ReturnStateSchema = z.object({ from: z.string().startsWith('/') });

/**
 * Gün 10: 503 / sunucuya ulaşılamıyor. Para güvende mesajı: kullanıcı "transferim kayboldu mu?" diye panik yapmasın.
 * Gün 11 (Gün 10 denetimi): "Tekrar dene" bu sayfayı değil, kullanıcıyı geldiği sayfaya döndürür; önbellekteki hatalı
 * sorgular sıfırlanır ki dönüşte yeniden istensin (yoksa aynı hata durumuyla tekrar buraya düşerdi).
 */
export function ServiceUnavailablePage() {
  const location = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const parsed = ReturnStateSchema.safeParse(location.state);
  const returnTo = parsed.success ? parsed.data.from : '/accounts';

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
              void queryClient.resetQueries({ predicate: (q) => q.state.status === 'error' });
              void navigate(returnTo, { replace: true });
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
