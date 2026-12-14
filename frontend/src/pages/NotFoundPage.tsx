import { StatusPage } from '../shared/ui/StatusPage';

export function NotFoundPage() {
  return (
    <StatusPage
      code="404"
      title="Sayfa bulunamadı"
      description="Aradığın sayfa taşınmış ya da hiç var olmamış olabilir."
    />
  );
}
