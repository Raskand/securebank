import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import TextField from '@mui/material/TextField';
import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router';
import { z } from 'zod';
import { LoginRequestSchema, type LoginRequest } from '../domain/auth';
import { useAuth } from '../features/auth/authContext';
import { PasswordField } from '../features/auth/PasswordField';
import { formatMmSs, useCountdown, type Lock } from '../features/auth/useCountdown';
import { isAppError, userMessage } from '../services/http/errors';

/** Yönlendirmeden gelen durum: kayıt sonrası kullanıcı adı, korumalı sayfadan gelindiyse dönüş adresi. */
const LoginStateSchema = z.object({
  registered: z.string().optional(),
  // '//kotu.site' gibi protokolsüz bir adres açık yönlendirme olurdu: tek '/' ile başlamalı
  from: z
    .string()
    .regex(/^\/(?!\/)/)
    .optional(),
  /** Gün 15: oturum düştü (refresh başarısız) */
  reason: z.enum(['expired', 'elsewhere']).optional(),
});

/** Kullanıcıya gösterilen TEK mesaj: kullanıcı yok mu, şifre mi yanlış, söylenmez (backend de söylemez). */
const INVALID_CREDENTIALS = 'Kullanıcı adı veya şifre hatalı.';

/**
 * Gün 13: giriş ekranı.
 * - Hata mesajı genel: backend'in detail'i değil sabit metin (backend değişse de sızıntı olmasın).
 * - 423: kilit mesajı + geri sayım (`retryAfterSeconds`), süre bitene kadar düğme pasif.
 * - `autocomplete`: `username` / `current-password` (parola yöneticileri doğru alanı doldursun).
 */
export function LoginPage() {
  const { login: signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const state = LoginStateSchema.safeParse(location.state).data;
  const [lock, setLock] = useState<(Lock & { username: string }) | null>(null);
  const remaining = useCountdown(lock);

  const form = useForm<LoginRequest>({
    resolver: zodResolver(LoginRequestSchema),
    defaultValues: { username: state?.registered ?? '', password: '' },
  });
  // Gün 13 fix: kilit kullanıcı adına özel; başka bir ad yazılınca düğme açılır
  const typedUsername = useWatch({ control: form.control, name: 'username' });
  const locked =
    lock !== null && remaining > 0 && lock.username === typedUsername.trim().toLowerCase();
  const login = useMutation({
    meta: { errorHandling: 'local' },
    mutationFn: (request: LoginRequest) => signIn(request),
  });

  const submit = form.handleSubmit(async (values) => {
    try {
      await login.mutateAsync(values);
      await navigate(state?.from ?? '/accounts', { replace: true });
    } catch (error) {
      form.resetField('password'); // hatalı denemede şifre alanı temizlenir
      if (isAppError(error) && error.kind === 'api' && error.status === 423) {
        const seconds = Math.max(1, Number(error.problem.retryAfterSeconds ?? 900));
        setLock((previous) => ({
          seconds,
          id: (previous?.id ?? 0) + 1,
          username: values.username.trim().toLowerCase(),
        }));
      }
    }
  });

  const failure = (() => {
    if (!login.isError || locked) return null;
    const error = login.error;
    if (
      isAppError(error) &&
      error.kind === 'api' &&
      (error.status === 401 || error.status === 423)
    ) {
      return error.status === 401 ? INVALID_CREDENTIALS : null;
    }
    return isAppError(error) ? userMessage(error) : 'Beklenmeyen bir hata oluştu.';
  })();

  return (
    <section aria-labelledby="giris-baslik" className="space-y-6">
      <h1 id="giris-baslik" className="text-2xl font-semibold text-fg">
        Giriş yap
      </h1>
      {state?.reason === 'elsewhere' && !login.isError && !login.isSuccess && (
        <Alert severity="info">
          Başka bir sekmede çıkış yapıldı ya da başka bir hesapla giriş yapıldı. Devam etmek için
          tekrar giriş yapın.
        </Alert>
      )}
      {state?.reason === 'expired' && !login.isError && !login.isSuccess && (
        <Alert severity="info">Oturumunuz sona erdi. Devam etmek için tekrar giriş yapın.</Alert>
      )}
      {state?.registered && !login.isError && (
        <Alert severity="success">Kaydın tamamlandı. Şimdi giriş yapabilirsin.</Alert>
      )}
      {failure && <Alert severity="error">{failure}</Alert>}
      {locked && (
        <Alert severity="warning" role="alert">
          Çok fazla hatalı deneme yapıldı. Güvenliğin için giriş{' '}
          <span aria-live="off">
            <strong>{formatMmSs(remaining)}</strong>
          </span>{' '}
          süreyle kilitlendi.
        </Alert>
      )}
      <form noValidate className="space-y-4" onSubmit={(e) => void submit(e)}>
        <TextField
          {...form.register('username')}
          label="Kullanıcı adı"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          fullWidth
          error={!!form.formState.errors.username}
          helperText={form.formState.errors.username?.message ?? ' '}
        />
        <PasswordField
          {...form.register('password')}
          label="Şifre"
          autoComplete="current-password"
          fullWidth
          error={!!form.formState.errors.password}
          helperText={form.formState.errors.password?.message ?? ' '}
        />
        <Button
          type="submit"
          variant="contained"
          fullWidth
          size="large"
          loading={login.isPending}
          disabled={locked}
        >
          Giriş yap
        </Button>
      </form>
      <p className="text-center text-sm text-fg-muted">
        Hesabın yok mu? <Link to="/register">Kayıt ol</Link>
      </p>
    </section>
  );
}
