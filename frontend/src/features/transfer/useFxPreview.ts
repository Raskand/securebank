import type { Account } from '../../domain/account';
import type { FxQuote } from '../../domain/fx';
import { parseUserAmount, toMinorUnits } from '../../domain/decimal';
import { DecimalStringSchema } from '../../domain/money';
import { useDebouncedValue } from '../../shared/hooks/useDebouncedValue';
import { useFxQuote } from './queries';

/**
 * Önizleme sorgusu sayfada: gösterilen kur, transfer isteğine `expectedFxRate` olarak da konur (Gün 17 fix: işlem
 * anındaki kur farklıysa backend 409 döner, kullanıcı habersiz başka kurla işlem yapmaz).
 */
export function useFxPreview(
  from: Account | undefined,
  to: Account | undefined,
  amountInput: string,
) {
  const debounced = useDebouncedValue(amountInput, 400);
  const parsed = parseUserAmount(debounced);
  const minor = parsed === null ? null : toMinorUnits(parsed);
  const amount =
    parsed !== null && minor !== null && minor > 0n ? DecimalStringSchema.parse(parsed) : undefined;
  const quote = useFxQuote(from?.currency, to?.currency, amount);
  return { quote, amount };
}

/**
 * Gün 18: gönderimde kullanılabilecek önizleme: yüklenmiş, önceki sorgunun yer tutucusu değil ve TAM BU tutar için.
 * Kullanıcı tutarı değiştirip debounce dolmadan gönderirse eski tutarın kuru/karşılığı onaylanmaz.
 */
export function currentQuote(
  preview: ReturnType<typeof useFxPreview>,
  amountInput: string,
): FxQuote | undefined {
  const data = preview.quote.data;
  // Gün 20: eski (stale) kurla gönderilmez; backend zaten 503 döner, kullanıcı boşuna onaylamasın
  if (!data || data.stale || preview.quote.isPlaceholderData || preview.quote.isError)
    return undefined;
  const parsed = parseUserAmount(amountInput);
  if (parsed === null || data.amount === undefined) return undefined;
  const minor = toMinorUnits(parsed);
  return minor !== null && minor === toMinorUnits(data.amount.amount) ? data : undefined;
}
