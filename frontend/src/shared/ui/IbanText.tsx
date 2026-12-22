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
    // Gün 20: dar ekranda IBAN grupları satır satır kırılıyordu; artık tek satır (MaskedIban)
    <span className={`inline-flex max-w-full min-w-0 items-center gap-1 font-mono ${className}`}>
      <MaskedIban masked={maskIban(iban)} />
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

/**
 * Gün 20: tek satır maskeli IBAN. Sığmazsa ORTADAKİ yıldızlar kısalır ("TR33 **** … 1326"): baştaki ülke/kontrol ve
 * sondaki 4 hane hesabı tanıtan kısım, her zaman görünür. Tam maskeli metin sr-only olarak da var (ekran okuyucu, metin araması).
 */
function MaskedIban({ masked }: { masked: string }) {
  if (masked.length <= 9) return <span className="whitespace-nowrap">{masked}</span>;
  const head = masked.slice(0, 5);
  const tail = masked.slice(-5); // boşlukla: kırpılan kutunun sonundaki boşluk görünmüyordu
  const middle = masked.slice(5, -5);
  return (
    <>
      {/* Ekran okuyucu ve metin araması için tek parça; görsel olan bölünmüş hâli aria-hidden */}
      <span className="sr-only">{masked}</span>
      <span className="flex min-w-0 whitespace-pre" aria-hidden>
        <span className="shrink-0">{head}</span>
        <span className="min-w-0 truncate">{middle}</span>
        <span className="shrink-0">{tail}</span>
      </span>
    </>
  );
}
