import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderRoute } from './test/renderRoute';

describe('route iskeleti', () => {
  it('/ adresi Hesaplarım ekranına yönlendirir ve sol menüyü gösterir', async () => {
    const { router } = renderRoute('/');

    expect(await screen.findByRole('heading', { name: 'Hesaplarım' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/accounts');

    const nav = screen.getByRole('navigation', { name: 'Ana menü' });
    expect(nav).toHaveTextContent('Para Transferi');
    expect(nav).toHaveTextContent('Admin');
  });

  it('menüden Para Transferi ekranına geçilir', async () => {
    const { router } = renderRoute('/accounts');

    await userEvent.click(screen.getByRole('link', { name: 'Para Transferi' }));

    expect(await screen.findByRole('heading', { name: 'Para Transferi' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/transfer');
  });

  it('hesap detayında IBAN maskelenmiş görünür', async () => {
    renderRoute('/accounts/TR330006100519786457841326');

    expect(await screen.findByText('IBAN: TR33 **** **** **** **** **** 1326')).toBeInTheDocument();
    expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();
  });

  it('login ekranı menüsüz açılır', async () => {
    renderRoute('/login');

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation', { name: 'Ana menü' })).not.toBeInTheDocument();
  });

  it('bilinmeyen adres 404 ekranını gösterir', async () => {
    renderRoute('/olmayan-sayfa');

    expect(await screen.findByRole('heading', { name: 'Sayfa bulunamadı' })).toBeInTheDocument();
  });
});
