import { StatusPage } from '../shared/ui/StatusPage';

/**
 * Gün 10: 403. Önyüzdeki yetki kontrolü (menüde gizleme) sadece kullanıcı deneyimi; asıl kontrol backend'de. Kullanıcı
 * adresi elle yazıp gelirse backend 403 döner ve bu ekran görünür.
 */
export function ForbiddenPage() {
  return (
    <StatusPage
      code="403"
      title="Bu sayfaya erişim yetkin yok"
      description="Bu işlem hesabının yetkileri dışında. Bir hata olduğunu düşünüyorsan müşteri hizmetleriyle iletişime geç."
    />
  );
}
