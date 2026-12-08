import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { saveUncertainTransfer } from '../../features/transfer/pendingTransferStore';
import { Tokens } from '../../services/tokens';
import { renderRoute } from '../../test/renderRoute';

/**
 * clearClientSession birim testi vardı; ÇAĞRILDIĞI yerler (SessionWatcher, AppLayout çıkışı) test edilmiyordu
 * (Gün 6 fix denetimi). Biri yarın eski `queryClient.clear()`'a dönerse bu testler kırılır.
 */
const STORE = 'securebank.transfer.uncertain';

describe('oturum kapanınca belirsiz transfer kaydı silinir', () => {
  it('session:expired olayı (refresh de başarısız) → kayıt yok', async () => {
    const { services } = renderRoute('/accounts');
    await screen.findByRole('heading', { name: 'Hesaplarım' });
    saveUncertainTransfer({ key: 'k', digest: 'd'.repeat(64) });

    act(() => {
      services.resolve(Tokens.events).emit('session:expired', { reason: 'refresh-failed' });
    });

    expect(sessionStorage.getItem(STORE)).toBeNull();
  });

  it('Çıkış yap → kayıt yok', async () => {
    const user = userEvent.setup();
    renderRoute('/accounts');
    await screen.findByRole('heading', { name: 'Hesaplarım' });
    saveUncertainTransfer({ key: 'k', digest: 'd'.repeat(64) });

    await user.click(screen.getByRole('button', { name: 'Kullanıcı menüsü' }));
    await user.click(await screen.findByRole('menuitem', { name: /Çıkış yap/ }));

    expect(sessionStorage.getItem(STORE)).toBeNull();
  });
});
