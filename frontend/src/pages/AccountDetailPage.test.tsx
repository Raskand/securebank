import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { TransactionSchema } from '../domain/transaction';
import { IBANS } from '../mocks/data';
import { db } from '../mocks/db';
import { server } from '../mocks/node';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/**
 * Gün 11: hesap hareketleri sunucu tarafında sayfalı. Grid'in her sayfa/sıralama değişikliği backend'e
 * `page/size/sort` (Spring Data Pageable) olarak gidiyor mu? İstekler MSW'de dinlenir.
 */
function captureTransactionRequests() {
  const requests: URLSearchParams[] = [];
  server.use(
    http.get('*/api/accounts/:iban/transactions', ({ request }) => {
      requests.push(new URL(request.url).searchParams);
      return undefined; // asıl handler yanıtlar
    }),
  );
  return requests;
}

const DETAIL = '/accounts/TR330006100519786457841326?from=2026-01-01&to=2026-12-31';

/** Birden çok sayfa olsun: seed'e 15 işlem daha (db her testten sonra sıfırlanıyor: test/setup.ts). */
beforeEach(() => {
  for (let i = 1; i <= 15; i++) {
    db.transactions.push(
      TransactionSchema.parse({
        id: crypto.randomUUID(),
        fromIban: IBANS.TRY,
        toIban: IBANS.ELIF,
        amount: { amount: `${String(i)}.00`, currency: 'TRY' },
        status: 'COMPLETED',
        createdAt: `2026-06-${String(i).padStart(2, '0')}T10:00:00Z`,
      }),
    );
  }
});

describe('Hesap hareketleri: sunucu tarafı sayfalama (Gün 11)', () => {
  it('ilk istek: page=0, size=10, en yeni önce; sonraki sayfa → page=1', async () => {
    const requests = captureTransactionRequests();
    const user = userEvent.setup();
    renderRoute(DETAIL, { container: createHttpTestContainer() });

    await screen.findByRole('grid', { name: 'Hesap hareketleri' });
    await waitFor(() => {
      expect(requests.at(-1)?.get('page')).toBe('0');
    });
    expect(requests.at(-1)?.get('size')).toBe('10');
    expect(requests.at(-1)?.get('sort')).toBe('createdAt,desc');
    expect(requests.at(-1)?.get('from')).toBe('2026-01-01');

    await user.click(screen.getByRole('button', { name: /sonraki sayfa/i }));

    await waitFor(() => {
      expect(requests.at(-1)?.get('page')).toBe('1');
    });
  });

  it('tutar sütununa göre sıralama sunucuya gider ve ilk sayfaya döner', async () => {
    const requests = captureTransactionRequests();
    const user = userEvent.setup();
    renderRoute(DETAIL, { container: createHttpTestContainer() });

    const grid = await screen.findByRole('grid', { name: 'Hesap hareketleri' });
    await user.click(screen.getByRole('button', { name: /sonraki sayfa/i }));
    await waitFor(() => {
      expect(requests.at(-1)?.get('page')).toBe('1');
    });

    await user.click(within(grid).getByRole('columnheader', { name: /Tutar/ }));

    await waitFor(() => {
      // Gün 12: ilk tıklama azalan (sortingOrder desc → asc; "sıralamasız" durum yok)
      expect(requests.at(-1)?.get('sort')).toBe('amount,desc');
    });
    expect(requests.at(-1)?.get('page')).toBe('0');
  });
});

describe('Aylık özet sekmesi (Gün 12)', () => {
  it('seçilen ayın toplamları backend procedure çıktısından; ay değişince yeniden istenir', async () => {
    const months: (string | null)[] = [];
    server.use(
      http.get('*/api/accounts/:iban/monthly-summary', ({ request }) => {
        months.push(new URL(request.url).searchParams.get('month'));
        return undefined;
      }),
    );
    const user = userEvent.setup();
    renderRoute(DETAIL, { container: createHttpTestContainer() });

    await user.click(await screen.findByRole('tab', { name: 'Aylık özet' }));
    const month = screen.getByLabelText('Ay');
    await user.clear(month);
    await user.type(month, '2026-06');

    await waitFor(() => {
      expect(months.at(-1)).toBe('2026-06');
    });
    const list = await screen.findByLabelText('2026-06 aylık özet');
    // beforeEach'te Haziran'da 1+2+…+15 = 120,00 TL giden
    expect(within(list).getByText(/120,00/)).toBeInTheDocument();
    expect(within(list).getByText('15')).toBeInTheDocument();
  });
});
