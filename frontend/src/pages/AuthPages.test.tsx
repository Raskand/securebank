import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { http, HttpResponse } from 'msw';
import { mockAuth } from '../mocks/handlers';
import { server } from '../mocks/node';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/** Gün 13: giriş ve kayıt ekranları, gerçek HTTP katmanı + MSW (backend ile aynı kurallar). */
function render(path: string) {
  const user = userEvent.setup();
  return { user, ...renderRoute(path, { container: createHttpTestContainer() }) };
}

async function fillLogin(user: ReturnType<typeof userEvent.setup>, name: string, password: string) {
  await user.type(await screen.findByLabelText('Kullanıcı adı'), name);
  await user.type(screen.getByLabelText('Şifre'), password);
  await user.click(screen.getByRole('button', { name: 'Giriş yap' }));
}

describe('Giriş (Gün 13)', () => {
  it('doğru autocomplete öznitelikleri; şifre göster/gizle', async () => {
    const { user } = render('/login');
    const password = await screen.findByLabelText('Şifre');
    expect(screen.getByLabelText('Kullanıcı adı')).toHaveAttribute('autocomplete', 'username');
    expect(password).toHaveAttribute('autocomplete', 'current-password');
    expect(password).toHaveAttribute('type', 'password');

    const toggle = screen.getByRole('button', { name: 'Şifreyi göster' });
    await user.click(toggle);

    expect(password).toHaveAttribute('type', 'text');
    expect(toggle).toHaveAttribute('aria-pressed', 'true');
  });

  it('hatalı giriş: genel mesaj (kullanıcı var mı yok mu söylenmez), şifre alanı temizlenir', async () => {
    const { user } = render('/login');
    await fillLogin(user, 'olmayan-kullanici', 'Yanlis.Sifre.1');

    expect(await screen.findByRole('alert')).toHaveTextContent('Kullanıcı adı veya şifre hatalı.');
    expect(screen.getByLabelText('Şifre')).toHaveValue('');
  });

  it('başarılı giriş hesaplara yönlendirir', async () => {
    const { user, router } = render('/login');
    await fillLogin(user, 'aras', 'Demo1234!');

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/accounts');
    });
  });

  it('423: kilit mesajı ve geri sayım, süre bitene kadar düğme pasif', async () => {
    mockAuth.loginFailures.set('aras', { count: 5, lockedUntil: Date.now() + 754_000 });
    const { user } = render('/login');
    await fillLogin(user, 'aras', 'Demo1234!');

    const alert = await screen.findByText(/süreyle kilitlendi/);
    expect(alert).toHaveTextContent(/12:3\d/);
    expect(screen.getByRole('button', { name: 'Giriş yap' })).toBeDisabled();
  });
});

describe('Gün 13 fix', () => {
  it('kilit kullanıcı adına özel: başka bir ad yazılınca giriş düğmesi açılır', async () => {
    mockAuth.loginFailures.set('aras', { count: 5, lockedUntil: Date.now() + 600_000 });
    const { user } = render('/login');
    await fillLogin(user, 'aras', 'Demo1234!');
    expect(await screen.findByText(/süreyle kilitlendi/)).toBeInTheDocument();
    const name = screen.getByLabelText('Kullanıcı adı');

    await user.clear(name);
    await user.type(name, 'admin');

    expect(screen.getByRole('button', { name: 'Giriş yap' })).toBeEnabled();
  });

  it('Türkçe I: "IRIS" şifresi "iris" kullanıcı adını içerir (backend ile aynı)', async () => {
    const { user } = render('/register');
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'iris');
    await user.type(screen.getByLabelText('Şifre'), 'IRIS.Sifre.2026');

    expect(screen.getByRole('list', { name: 'Şifre kuralları' })).toHaveTextContent(
      'Kullanıcı adını içermemeli: karşılanmadı',
    );
  });
});

describe('Kayıt (Gün 13)', () => {
  it('şifre kuralları canlı güncellenir', async () => {
    const { user } = render('/register');
    const rules = await screen.findByRole('list', { name: 'Şifre kuralları' });
    expect(rules).toHaveTextContent('En az 10 karakter: karşılanmadı');

    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');

    expect(rules).toHaveTextContent('En az 10 karakter: karşılandı');
    expect(rules).toHaveTextContent('En az bir özel karakter (! . - _ @ # gibi): karşılandı');
    expect(screen.getByLabelText('Şifre')).toHaveAttribute('autocomplete', 'new-password');
  });

  it('zayıf şifre gönderilmez; şifreler aynı değilse uyarı', async () => {
    const { user } = render('/register');
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'yeni.kullanici');
    await user.type(screen.getByLabelText('Şifre'), 'kisa');
    await user.type(screen.getByLabelText('Şifre (tekrar)'), 'baska');
    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));

    expect(await screen.findByText('Şifre kuralları karşılanmıyor')).toBeInTheDocument();
    expect(screen.getByText('Şifreler aynı değil')).toBeInTheDocument();
    expect(mockAuth.registeredUsers).toHaveLength(0);
  });

  it('başarılı kayıt → giriş ekranı, kullanıcı adı dolu ve başarı mesajı; yeni kullanıcı giriş yapabilir', async () => {
    const { user, router } = render('/register');
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'yeni.kullanici');
    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.type(screen.getByLabelText('Şifre (tekrar)'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/login');
    });
    expect(await screen.findByText(/Kaydın tamamlandı/)).toBeInTheDocument();
    expect(screen.getByLabelText('Kullanıcı adı')).toHaveValue('yeni.kullanici');

    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/accounts');
    });
  });

  it('409: kullanıcı adı alınmış → alanın altında', async () => {
    const { user } = render('/register');
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'aras');
    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.type(screen.getByLabelText('Şifre (tekrar)'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));

    expect(await screen.findByText('Bu kullanıcı adı kullanılamıyor.')).toBeInTheDocument();
  });

  it('alana eşlenemeyen hata üstte görünür; sonraki gönderimde asılı kalmaz (Gün 14)', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/auth/register', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json(
              {
                status: 400,
                title: 'Geçersiz istek',
                detail: 'Davet kodu gerekli.',
                code: 'INVITE_REQUIRED',
                errors: { inviteCode: ['Zorunlu'] },
              },
              { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
            )
          : HttpResponse.json(
              {
                status: 409,
                title: 'Çakışma',
                detail: 'Bu kullanıcı adı kullanılamıyor.',
                code: 'USERNAME_TAKEN',
              },
              { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
            );
      }),
    );
    const { user } = render('/register');
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'yeni.kullanici');
    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.type(screen.getByLabelText('Şifre (tekrar)'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Davet kodu gerekli.');

    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));

    expect(await screen.findByText('Bu kullanıcı adı kullanılamıyor.')).toBeInTheDocument();
    expect(screen.queryByText('Davet kodu gerekli.')).not.toBeInTheDocument();
  });
});
