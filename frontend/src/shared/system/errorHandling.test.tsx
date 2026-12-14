import { useQuery } from '@tanstack/react-query';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../AppProviders';
import { ApiError, NetworkError } from '../../services/http/errors';
import type { AccountService } from '../../services/accounts/AccountService';
import { Tokens } from '../../services/tokens';
import { createTestContainer, renderRoute } from '../../test/renderRoute';
import { createQueryClient } from '../lib/queryClient';
import { RouteErrorPage } from './RouteErrorPage';

/** Gün 10: hata sınırları, durum sayfaları ve ağ bandı. */

function Boom({ error }: { error: Error }): never {
  throw error;
}

function renderWithRouteError(error: Error) {
  const router = createMemoryRouter(
    [{ path: '/', element: <Boom error={error} />, errorElement: <RouteErrorPage /> }],
    { initialEntries: ['/'] },
  );
  render(
    <AppProviders container={createTestContainer()} queryClient={createQueryClient()}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('hata ekranları (Gün 10)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('route render hatası → beyaz ekran yerine RouteErrorPage; stack kullanıcıya gösterilmez', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderWithRouteError(new TypeError("Cannot read properties of undefined (reading 'iban')"));

    expect(screen.getByRole('heading', { name: 'Bir şeyler ters gitti' })).toBeInTheDocument();
    expect(screen.queryByText(/Cannot read properties/)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sayfayı yenile' })).toBeInTheDocument();
  });

  it('yeni sürüm sonrası chunk yüklenemezse "Uygulama güncellendi"', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderWithRouteError(
      new TypeError('Failed to fetch dynamically imported module: /assets/TransferPage-abc123.js'),
    );

    expect(screen.getByRole('heading', { name: 'Uygulama güncellendi' })).toBeInTheDocument();
  });

  it('router dışındaki render hatası global AppErrorBoundary ile yakalanır', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    render(
      <AppProviders container={createTestContainer()} queryClient={createQueryClient()}>
        <Boom error={new Error('sağlayıcıda hata')} />
      </AppProviders>,
    );

    expect(screen.getByRole('heading', { name: 'Bir şeyler ters gitti' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Uygulamayı yeniden başlat' })).toBeInTheDocument();
  });

  it.each([
    [new ApiError(403, { title: 'Yetkisiz' }), 'Bu sayfaya erişim yetkin yok'],
    [new ApiError(503, { title: 'Bakımda' }), 'Servis şu an kullanılamıyor'],
  ])('hesap detayı %s → durum sayfası', async (error, heading) => {
    const failing: Pick<AccountService, 'getByIban'> = { getByIban: () => Promise.reject(error) };
    const base = createTestContainer();
    const real = base.resolve(Tokens.accounts);
    const container = base.createScope().registerValue(Tokens.accounts, {
      list: (s) => real.list(s),
      summary: (s) => real.summary(s),
      listTransactions: (i, q, s) => real.listTransactions(i, q, s),
      getStatement: (i, r, s) => real.getStatement(i, r, s),
      open: (r) => real.open(r),
      getByIban: failing.getByIban,
    } satisfies AccountService);

    renderRoute('/accounts/TR330006100519786457841326', { container });

    expect(await screen.findByRole('heading', { name: heading }, { timeout: 4000 })).toBeVisible();
  });
});

describe('servis kullanılamıyor → Tekrar dene (Gün 11, Gün 10 denetimi)', () => {
  it('kullanıcıyı geldiği hesap sayfasına döndürür ve servis düzelince veri gelir', async () => {
    let failing = true;
    const base = createTestContainer();
    const real = base.resolve(Tokens.accounts);
    const container = base.createScope().registerValue(Tokens.accounts, {
      list: (s) => real.list(s),
      summary: (s) => real.summary(s),
      listTransactions: (i, q, s) => real.listTransactions(i, q, s),
      getStatement: (i, r, s) => real.getStatement(i, r, s),
      open: (r) => real.open(r),
      getByIban: (i, s) =>
        failing ? Promise.reject(new NetworkError(new Error('ağ yok'))) : real.getByIban(i, s),
    } satisfies AccountService);
    const user = userEvent.setup();
    const { router } = renderRoute('/accounts/TR330006100519786457841326', { container });

    await screen.findByRole('heading', { name: 'Servis şu an kullanılamıyor' }, { timeout: 4000 });
    failing = false;
    await user.click(screen.getByRole('button', { name: 'Tekrar dene' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/accounts/TR330006100519786457841326');
    });
    expect(await screen.findByTestId('account-balance')).toBeInTheDocument();
  });
});

function NetworkProbe({ fail }: { fail: boolean }) {
  useQuery({
    queryKey: ['probe', fail],
    queryFn: () => (fail ? Promise.reject(new NetworkError(new Error('x'))) : Promise.resolve(1)),
    retry: false,
  });
  return null;
}

describe('ağ bandı (Gün 10)', () => {
  function renderProbe(fail: boolean) {
    const queryClient = createQueryClient();
    const view = render(
      <AppProviders container={createTestContainer()} queryClient={queryClient}>
        <NetworkProbe fail={fail} />
      </AppProviders>,
    );
    return { ...view, queryClient };
  }

  it('tarayıcı çevrimdışı olunca bant görünür, çevrimiçi olunca kalkar', () => {
    renderProbe(false);

    act(() => {
      window.dispatchEvent(new Event('offline'));
    });
    expect(screen.getByRole('alert')).toHaveTextContent('Sunucuya ulaşılamıyor');

    act(() => {
      window.dispatchEvent(new Event('online'));
    });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('sorgu sunucuya hiç ulaşamazsa (NetworkError) bant görünür', async () => {
    renderProbe(true);

    expect(await screen.findByRole('alert')).toHaveTextContent('İnternet bağlantını kontrol et');
  });
});
