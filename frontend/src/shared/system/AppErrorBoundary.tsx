import Button from '@mui/material/Button';
import { Component, type ErrorInfo, type ReactNode } from 'react';
import { StatusPage } from '../ui/StatusPage';

type Props = { children: ReactNode };
type State = { failed: boolean };

/**
 * Gün 10: global hata sınırı. Router'ın `errorElement`'i route içindeki hataları yakalar; bu sınıf onun DIŞINDA
 * kalanları (sağlayıcılar, bildirim merkezi, router'ın kendisi). React'te hata sınırı hâlâ sadece class component
 * ile yazılabiliyor (`getDerivedStateFromError` / `componentDidCatch` hook karşılığı yok).
 *
 * Not: olay işleyicilerdeki ve async koddaki hatalar sınırlara düşmez; onlar TanStack Query'nin hata durumu ve
 * MutationErrorNotifier ile ele alınıyor.
 */
export class AppErrorBoundary extends Component<Props, State> {
  override state: State = { failed: false };

  static getDerivedStateFromError(): State {
    return { failed: true };
  }

  override componentDidCatch(error: Error, info: ErrorInfo): void {
    console.error('Yakalanmamış render hatası', error, info.componentStack);
  }

  override render() {
    if (!this.state.failed) return this.props.children;
    return (
      <StatusPage
        code="Hata"
        title="Bir şeyler ters gitti"
        description="Uygulama beklenmeyen bir hatayla karşılaştı. Hesapların ve işlemlerin güvende."
        actions={
          <Button
            variant="contained"
            onClick={() => {
              window.location.assign('/accounts');
            }}
          >
            Uygulamayı yeniden başlat
          </Button>
        }
      />
    );
  }
}
