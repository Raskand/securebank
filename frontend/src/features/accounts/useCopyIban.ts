import { useService } from '../../services/container/useService';
import { Tokens } from '../../services/tokens';

/**
 * Tam IBAN'ı panoya kopyalar; ekranda maskeli kalır. Sonuç NotificationCenter'da bildirim olarak görünür.
 * Clipboard API sadece güvenli bağlamda (https/localhost) ve kullanıcı etkileşimiyle çalışır; desteklenmezse hata bildirimi.
 */
export function useCopyIban() {
  const events = useService(Tokens.events);
  return async (iban: string) => {
    try {
      if (!('clipboard' in navigator)) throw new Error('Clipboard API yok');
      await navigator.clipboard.writeText(iban);
      events.emit('notify', { severity: 'success', message: 'IBAN kopyalandı' });
    } catch {
      events.emit('notify', { severity: 'error', message: 'IBAN kopyalanamadı' });
    }
  };
}
