import IconButton from '@mui/material/IconButton';
import Tooltip from '@mui/material/Tooltip';
import { Copy } from 'lucide-react';
import { maskIban } from '../lib/format';
import { useCopyIban } from '../lib/useCopyIban';

type Props = {
  iban: string;
  /** Tam IBAN'ı panoya kopyalayan düğme. Ekranda her zaman MASKELİ gösterilir. */
  copyable?: boolean;
  className?: string;
};

/**
 * IBAN gösteriminin TEK yolu (Gün 7 refactor: 11 yerde `maskIban` + elle `font-mono` vardı).
 * Güvenlik kuralı tek yerde: ekranda maskeli (TR33 **** … 1326), kopyalanınca tam.
 */
export function IbanText({ iban, copyable = false, className = '' }: Props) {
  const copyIban = useCopyIban();
  return (
    <span className={`inline-flex items-center gap-1 font-mono ${className}`}>
      {maskIban(iban)}
      {copyable && (
        <Tooltip title="Tam IBAN'ı kopyala">
          <IconButton
            size="small"
            // Sayfada birden çok hesap olabilir: ekran okuyucu düğmeleri ayırt edebilsin (maskeli IBAN ile)
            aria-label={`IBAN'ı kopyala: ${maskIban(iban)}`}
            onClick={() => void copyIban(iban)}
          >
            <Copy size={14} aria-hidden />
          </IconButton>
        </Tooltip>
      )}
    </span>
  );
}
