import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Transfer } from '../domain/transfer';
import { IBANS } from '../mocks/data';
import { db } from '../mocks/db';
import { maskIban } from '../shared/lib/format';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

const ID = '5b0c9d8e-7f6a-4b3c-9d2e-1f0a9b8c7d6e';

function seedTransfer(overrides: Partial<Transfer> = {}) {
  db.transfers.set(ID, {
    id: ID,
    fromIban: IBANS.TRY as Transfer['fromIban'],
    toIban: 'TR640006200000000012345678' as Transfer['toIban'],
    amount: { amount: '1250.00' as Transfer['amount']['amount'], currency: 'TRY' },
    status: 'COMPLETED',
    createdAt: '2026-12-19T11:42:07Z',
    ...overrides,
  });
}

/** Gün 18: dekont: işlem no, tarih, maskeli IBAN'lar, tutar, durum; "Yazdır" tarayıcının yazdırma penceresini açar. */
describe('Dekont (Gün 18)', () => {
  it('işlem bilgileri maskeli IBAN’larla; Yazdır window.print çağırır', async () => {
    seedTransfer();
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined);
    const user = userEvent.setup();
    renderRoute(`/transfer/${ID}/receipt`, { container: createHttpTestContainer() });

    const summary = await screen.findByLabelText('Transfer bilgileri');
    expect(summary).toHaveTextContent(ID);
    expect(summary).toHaveTextContent(maskIban(IBANS.TRY));
    expect(summary).not.toHaveTextContent(IBANS.TRY);
    expect(summary).toHaveTextContent('₺1.250,00');
    expect(summary).toHaveTextContent('19 Aralık 2026');
    expect(screen.getByText('Transfer tamamlandı')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Yazdır' }));
    expect(print).toHaveBeenCalledTimes(1);
    print.mockRestore();
  });

  it('Gün 19: döviz transferinin dekontunda kur ve hesaba geçen tutar', async () => {
    seedTransfer({
      fromIban: IBANS.USD as Transfer['fromIban'],
      toIban: IBANS.TRY as Transfer['toIban'],
      amount: { amount: '10.00' as Transfer['amount']['amount'], currency: 'USD' },
      creditedAmount: { amount: '345.00' as Transfer['amount']['amount'], currency: 'TRY' },
      fxRate: '34.50000000' as NonNullable<Transfer['fxRate']>,
    });
    renderRoute(`/transfer/${ID}/receipt`, { container: createHttpTestContainer() });

    const summary = await screen.findByLabelText('Transfer bilgileri');
    expect(summary).toHaveTextContent('Hesaba geçen');
    expect(summary).toHaveTextContent('₺345,00');
    expect(summary).toHaveTextContent('1 USD = 34.50000000 TRY');
  });

  it('iptal edilen transferin dekontu durumu açıkça söyler', async () => {
    seedTransfer({ status: 'CANCELLED' });
    renderRoute(`/transfer/${ID}/receipt`, { container: createHttpTestContainer() });

    const heading = await screen.findByRole('heading', { name: 'Dekont' });
    expect(
      within(heading.parentElement ?? document.body).getByText(/iptal edildi/),
    ).toBeInTheDocument();
  });
});
