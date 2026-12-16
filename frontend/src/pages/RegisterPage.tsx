import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import TextField from '@mui/material/TextField';
import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { z } from 'zod';
import { RegisterRequestSchema } from '../domain/auth';
import { passwordViolations } from '../domain/passwordPolicy';
import { PasswordChecklist } from '../features/auth/PasswordChecklist';
import { PasswordField } from '../features/auth/PasswordField';
import { useService } from '../services/container/useService';
import { isAppError } from '../services/http/errors';
import { Tokens } from '../services/tokens';
import { applyFieldErrors, toastFor } from '../shared/lib/apiErrors';

const RegisterFormSchema = RegisterRequestSchema.extend({ confirm: z.string() })
  .superRefine((v, ctx) => {
    if (passwordViolations(v.password, v.username).length > 0) {
      ctx.addIssue({
        code: 'custom',
        path: ['password'],
        message: 'Şifre kuralları karşılanmıyor',
      });
    }
  })
  .refine((v) => v.password === v.confirm, { error: 'Şifreler aynı değil', path: ['confirm'] });
type RegisterForm = z.infer<typeof RegisterFormSchema>;

/**
 * Gün 13: kayıt ekranı. Şifre kuralları yazarken canlı (PasswordChecklist); sunucunun 400'ü (WEAK_PASSWORD) alanın
 * altında, 409 (USERNAME_TAKEN) kullanıcı adının altında. Başarıda giriş ekranına (kullanıcı adı dolu, başarı mesajı):
 * kayıt otomatik oturum açmaz (Gün 15'te e-posta doğrulaması gibi bir adım araya girebilsin).
 */
export function RegisterPage() {
  const auth = useService(Tokens.auth);
  const navigate = useNavigate();
  const [unmapped, setUnmapped] = useState(false);
  const form = useForm<RegisterForm>({
    resolver: zodResolver(RegisterFormSchema),
    mode: 'onTouched',
    defaultValues: { username: '', password: '', confirm: '' },
  });
  const [username, password] = useWatch({ control: form.control, name: ['username', 'password'] });
  const register = useMutation({
    meta: { errorHandling: 'local' },
    mutationFn: ({ username, password }: RegisterForm) => auth.register({ username, password }),
  });

  const submit = form.handleSubmit(async (values) => {
    // Gün 14 (Gün 13 fix denetimi): önceki denemenin genel hatası yeni gönderimde asılı kalmasın
    setUnmapped(false);
    try {
      const user = await register.mutateAsync(values);
      await navigate('/login', { replace: true, state: { registered: user.username } });
    } catch (error) {
      if (isAppError(error) && error.kind === 'api' && error.problem.code === 'USERNAME_TAKEN') {
        form.setError(
          'username',
          { message: 'Bu kullanıcı adı kullanılamıyor.' },
          { shouldFocus: true },
        );
        return;
      }
      // Gün 13 fix: alana eşlenemeyen 400/409 da görünsün
      setUnmapped(!applyFieldErrors(error, form.setError, ['username', 'password']));
    }
  });

  const generalError =
    register.isError &&
    (unmapped ||
      !(
        isAppError(register.error) &&
        register.error.kind === 'api' &&
        [400, 409].includes(register.error.status)
      ))
      ? toastFor(register.error)?.message
      : undefined;

  return (
    <section aria-labelledby="kayit-baslik" className="space-y-6">
      <h1 id="kayit-baslik" className="text-2xl font-semibold text-fg">
        Kayıt ol
      </h1>
      {generalError && <Alert severity="error">{generalError}</Alert>}
      <form noValidate className="space-y-4" onSubmit={(e) => void submit(e)}>
        <TextField
          {...form.register('username')}
          label="Kullanıcı adı"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          fullWidth
          error={!!form.formState.errors.username}
          helperText={
            form.formState.errors.username?.message ?? 'Harf, rakam, nokta, tire, alt çizgi'
          }
        />
        <PasswordField
          {...form.register('password')}
          label="Şifre"
          autoComplete="new-password"
          fullWidth
          error={!!form.formState.errors.password}
          helperText={form.formState.errors.password?.message ?? ' '}
          slotProps={{ htmlInput: { 'aria-describedby': 'sifre-kurallari' } }}
        />
        <div id="sifre-kurallari">
          <PasswordChecklist password={password} username={username} />
        </div>
        <PasswordField
          {...form.register('confirm')}
          label="Şifre (tekrar)"
          autoComplete="new-password"
          fullWidth
          error={!!form.formState.errors.confirm}
          helperText={form.formState.errors.confirm?.message ?? ' '}
        />
        <Button
          type="submit"
          variant="contained"
          fullWidth
          size="large"
          loading={register.isPending}
        >
          Kayıt ol
        </Button>
      </form>
      <p className="text-center text-sm text-fg-muted">
        Zaten hesabın var mı? <Link to="/login">Giriş yap</Link>
      </p>
    </section>
  );
}
