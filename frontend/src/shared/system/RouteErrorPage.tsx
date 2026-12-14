import Button from '@mui/material/Button';
import { useEffect } from 'react';
import { isRouteErrorResponse, useRouteError } from 'react-router';
import { StatusPage } from '../ui/StatusPage';

/**
 * Yeni sürüm yayınlandıktan sonra eski sekmedeki uygulama, artık sunucuda olmayan bir chunk'ı (eski hash'li dosya)
 * istemeye çalışır: route bazlı code splitting'in bilinen yan etkisi. Çözüm: sayfayı yenilemek.
 */
function isChunkLoadError(error: unknown): boolean {
  return (
    error instanceof Error &&
    /Failed to fetch dynamically imported module|Importing a module script failed|error loading dynamically imported module/i.test(
      error.message,
    )
  );
}

/**
 * Gün 10: route seviyesindeki hata ekranı (`errorElement`). Bir sayfa render sırasında hata fırlatırsa ya da lazy
 * chunk yüklenemezse beyaz ekran yerine bu görünür. Teknik ayrıntı (stack) kullanıcıya gösterilmez, konsola yazılır
 * (üretimde bir hata izleme servisine gidecek yer burası).
 */
export function RouteErrorPage() {
  const error = useRouteError();

  useEffect(() => {
    console.error('Route hatası', error);
  }, [error]);

  if (isRouteErrorResponse(error) && error.status === 404) {
    return (
      <StatusPage
        code="404"
        title="Sayfa bulunamadı"
        description="Aradığın sayfa taşınmış ya da hiç var olmamış olabilir."
      />
    );
  }

  const reload = (
    <Button
      variant="contained"
      onClick={() => {
        window.location.reload();
      }}
    >
      Sayfayı yenile
    </Button>
  );

  if (isChunkLoadError(error)) {
    return (
      <StatusPage
        code="↻"
        title="Uygulama güncellendi"
        description="Yeni bir sürüm yayınlandı. Devam etmek için sayfayı yenile."
        actions={reload}
      />
    );
  }

  return (
    <StatusPage
      code="Hata"
      title="Bir şeyler ters gitti"
      description="Beklenmeyen bir hata oluştu. Hesapların ve işlemlerin güvende; sayfayı yenileyip tekrar dene."
      actions={reload}
    />
  );
}
