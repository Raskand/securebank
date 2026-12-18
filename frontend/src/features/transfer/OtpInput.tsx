import { useRef, type ClipboardEvent, type KeyboardEvent } from 'react';

const LENGTH = 6;

/**
 * Gün 17: 6 haneli kod girişi. Her hane ayrı kutu; tek bir `value` (string) dışarıda tutulur (kontrollü bileşen).
 * Boş hane boşlukla temsil edilir ("12 456"); kod tamam mı: `isCompleteOtp(value)` (domain/transfer).
 *
 * - Rakam yazılınca odak sonraki kutuya geçer; Backspace boş kutuda bir öncekine döner, ok tuşları gezinir.
 * - Yapıştırma: "123 456" ya da "Kodunuz: 123456" gibi metinden rakamlar alınır, kutulara dağıtılır.
 * - İlk kutuda `autoComplete="one-time-code"`: iOS/Android SMS'ten gelen kodu önerir (tamamını ilk kutuya yazar;
 *   onChange bunu yapıştırma gibi dağıtır).
 * - Erişilebilirlik: kutular bir `group` içinde, her biri "Kod hanesi 2/6" diye okunur.
 */
export function OtpInput({
  value,
  onChange,
  disabled = false,
  invalid = false,
  label = 'Onay kodu',
  autoFocus = false,
}: {
  value: string;
  onChange: (value: string) => void;
  disabled?: boolean;
  invalid?: boolean;
  label?: string;
  /** Gün 17 fix: ekran açılınca (ve hatalı koddan sonra yeniden kurulunca) ilk kutu odaklansın */
  autoFocus?: boolean;
}) {
  const inputs = useRef<(HTMLInputElement | null)[]>([]);
  // Boş hane ' ' ile tutulur: ortadan bir hane silinince sonrakiler sola kaymasın
  const digits = Array.from({ length: LENGTH }, (_, i) => (value[i] ?? '').trim());
  const emit = (next: string[]) => {
    onChange(
      next
        .map((d) => d || ' ')
        .join('')
        .trimEnd(),
    );
  };

  const focus = (index: number) => {
    const target = inputs.current[Math.max(0, Math.min(LENGTH - 1, index))];
    target?.focus();
    target?.select();
  };

  /** `from` konumundan itibaren rakamları yerleştir; odak ilk boş kutuya (ya da sona) */
  const fill = (from: number, text: string) => {
    const incoming = text.replace(/\D/g, '');
    if (!incoming) return;
    const next = digits.slice();
    for (let i = 0; i < incoming.length && from + i < LENGTH; i++)
      next[from + i] = incoming[i] ?? '';
    emit(next);
    focus(Math.min(from + incoming.length, LENGTH - 1));
  };

  const onKeyDown = (index: number, event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Backspace' && !digits[index]) {
      event.preventDefault();
      const next = digits.slice();
      next[index - 1] = '';
      if (index > 0) emit(next);
      focus(index - 1);
    } else if (event.key === 'ArrowLeft') {
      event.preventDefault();
      focus(index - 1);
    } else if (event.key === 'ArrowRight') {
      event.preventDefault();
      focus(index + 1);
    }
  };

  const onPaste = (index: number, event: ClipboardEvent<HTMLInputElement>) => {
    event.preventDefault();
    fill(index, event.clipboardData.getData('text'));
  };

  return (
    <div role="group" aria-label={label} className="flex justify-center gap-2">
      {digits.map((digit, index) => (
        <input
          // Konum sabit (6 kutu, sırası değişmez): index anahtar olarak güvenli
          key={index}
          ref={(el) => {
            inputs.current[index] = el;
          }}
          value={digit}
          disabled={disabled}
          inputMode="numeric"
          autoComplete={index === 0 ? 'one-time-code' : 'off'}
          autoFocus={autoFocus && index === 0}
          maxLength={index === 0 ? LENGTH : 1}
          aria-label={`Kod hanesi ${String(index + 1)}/${String(LENGTH)}`}
          aria-invalid={invalid || undefined}
          className={`h-14 w-12 rounded-lg border bg-surface text-center font-mono text-2xl text-fg outline-none focus:border-primary focus:ring-2 focus:ring-primary/30 disabled:opacity-60 ${
            invalid ? 'border-red-500' : 'border-border'
          }`}
          onChange={(event) => {
            const text = event.target.value;
            if (text === '') {
              const next = digits.slice();
              next[index] = '';
              emit(next);
              return;
            }
            // Tek kutuya birden fazla rakam (otomatik doldurma) da yapıştırma gibi dağıtılır
            fill(index, text.length > 1 && digit ? text.replace(digit, '') : text);
          }}
          onKeyDown={(event) => {
            onKeyDown(index, event);
          }}
          onPaste={(event) => {
            onPaste(index, event);
          }}
          onFocus={(event) => {
            event.target.select();
          }}
        />
      ))}
    </div>
  );
}
