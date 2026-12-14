import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogContentText from '@mui/material/DialogContentText';
import DialogTitle from '@mui/material/DialogTitle';
import FormControl from '@mui/material/FormControl';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormHelperText from '@mui/material/FormHelperText';
import FormLabel from '@mui/material/FormLabel';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import {
  OpenAccountRequestSchema,
  type Account,
  type OpenAccountRequest,
} from '../../domain/account';
import { CurrencySchema } from '../../domain/money';
import { applyFieldErrors, toastFor } from '../../shared/lib/apiErrors';
import { CURRENCY_LABEL } from './currency';
import { useOpenAccount } from './queries';

type Props = {
  open: boolean;
  onClose: () => void;
  /** Hesap açıldı: sayfa yeni hesabı seçebilsin. */
  onOpened: (account: Account) => void;
};

/**
 * Gün 8: hesap aç modalı.
 * - Çift gönderim: istek sürerken düğme pasif ve modal kapatılamaz (isPending).
 * - 400 alan hatası → ilgili alanın altında (applyFieldErrors); diğer hatalar (409, 5xx...) modalın içinde, merkezi
 *   bildirimle AYNI mesajla (toastFor). Neden Snackbar değil: açık modal arka planı aria-hidden yapar; dışarıdaki
 *   Snackbar'ı ekran okuyucu duyurmaz, modal onu görsel olarak da örter. Modal açık kalır, kullanıcı tekrar dener.
 */
export function OpenAccountDialog({ open, onClose, onOpened }: Props) {
  const mutation = useOpenAccount();
  const form = useForm<OpenAccountRequest>({
    resolver: zodResolver(OpenAccountRequestSchema),
    defaultValues: { currency: 'TRY' },
  });
  const busy = mutation.isPending;
  /** Hata forma eşlendi mi? Eşlenmediyse (ör. backend bilinmeyen bir alan için 400 döndü) genel uyarı gösterilir. */
  const [fieldMapped, setFieldMapped] = useState(false);

  const close = () => {
    if (busy) return;
    form.reset();
    mutation.reset();
    onClose();
  };

  const submit = form.handleSubmit(async (values) => {
    try {
      const account = await mutation.mutateAsync(values);
      form.reset();
      onOpened(account);
    } catch (error) {
      setFieldMapped(applyFieldErrors(error, form.setError, ['currency']));
    }
  });

  const currencyError = form.formState.errors.currency?.message;
  const failure = mutation.isError && !fieldMapped ? toastFor(mutation.error) : null;

  return (
    <Dialog open={open} onClose={close} aria-labelledby="hesap-ac-baslik" fullWidth maxWidth="xs">
      <form onSubmit={(e) => void submit(e)} noValidate>
        <DialogTitle id="hesap-ac-baslik">Yeni hesap aç</DialogTitle>
        <DialogContent>
          <DialogContentText className="mb-4">
            Hesap bakiyesi 0 ile açılır; IBAN'ı banka üretir.
          </DialogContentText>
          {failure && (
            <Alert severity={failure.severity} className="mb-4">
              {failure.message}
            </Alert>
          )}
          <FormControl error={currencyError !== undefined} disabled={busy}>
            <FormLabel id="hesap-ac-para-birimi">Para birimi</FormLabel>
            <Controller
              name="currency"
              control={form.control}
              render={({ field }) => (
                <RadioGroup
                  {...field}
                  aria-labelledby="hesap-ac-para-birimi"
                  aria-describedby={currencyError ? 'hesap-ac-para-birimi-hata' : undefined}
                >
                  {CurrencySchema.options.map((currency) => (
                    <FormControlLabel
                      key={currency}
                      value={currency}
                      control={<Radio />}
                      label={`${CURRENCY_LABEL[currency]} (${currency})`}
                    />
                  ))}
                </RadioGroup>
              )}
            />
            {currencyError && (
              <FormHelperText id="hesap-ac-para-birimi-hata">{currencyError}</FormHelperText>
            )}
          </FormControl>
        </DialogContent>
        <DialogActions>
          <Button onClick={close} disabled={busy}>
            Vazgeç
          </Button>
          <Button type="submit" variant="contained" loading={busy}>
            Hesap aç
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
