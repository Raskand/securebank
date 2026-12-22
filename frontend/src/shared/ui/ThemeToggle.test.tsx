import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderRoute } from '../../test/renderRoute';

describe('Tema geçişi (Gün 20)', () => {
  it('koyu temaya geçer, html sınıfı ve tercih kalıcı', async () => {
    const user = userEvent.setup();
    renderRoute('/accounts');

    const toggle = await screen.findByRole('button', { name: 'Koyu temaya geç' });
    await user.click(toggle);

    expect(document.documentElement).toHaveClass('dark');
    expect(localStorage.getItem('mui-mode')).toBe('dark');
    expect(screen.getByRole('button', { name: 'Açık temaya geç' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Açık temaya geç' }));
    expect(document.documentElement).toHaveClass('light');
  });
});
