import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { SearchX } from 'lucide-react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { MoneySchema } from '../../domain/money';
import { AppProviders } from '../../AppProviders';
import { ApiError } from '../../services/http/errors';
import { createTestContainer } from '../../test/renderRoute';
import { createQueryClient } from '../lib/queryClient';
import { EmptyState } from './EmptyState';
import { ErrorState } from './ErrorState';
import { IbanText } from './IbanText';
import { MoneyText } from './MoneyText';
import { PageHeader } from './PageHeader';
import { StatusChip } from './StatusChip';

const IBAN = 'TR330006100519786457841326';
const money = MoneySchema.parse({ amount: '85000.00', currency: 'TRY' });

describe('ortak bileşenler (Gün 7)', () => {
  it('MoneyText: biçimli tutar; yönde işaret METİN, ekran okuyucuya yön adı', () => {
    const { rerender } = render(<MoneyText money={money} />);
    expect(screen.getByText('₺85.000,00')).toBeInTheDocument();

    rerender(<MoneyText money={money} direction="outgoing" />);
    const el = screen.getByText(
      (_, e) =>
        e?.textContent === 'Giden −₺85.000,00' &&
        e.tagName === 'SPAN' &&
        e.querySelector('.sr-only') !== null,
    );
    // Yön adı görünmez METİN (ekran okuyucu okur), işaret ekran okuyucudan gizli, aria-label yok
    expect(el.querySelector('.sr-only')).toHaveTextContent('Giden');
    expect(el.querySelector('[aria-hidden]')).toHaveTextContent('−');
    expect(el).not.toHaveAttribute('aria-label');
  });

  it('IbanText: ekranda maskeli; kopyalanınca TAM IBAN panoya', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    try {
      render(
        <AppProviders container={createTestContainer()} queryClient={createQueryClient()}>
          <IbanText iban={IBAN} copyable />
        </AppProviders>,
      );
      expect(screen.getByText('TR33 **** **** **** **** **** 1326')).toBeInTheDocument();
      expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();

      await userEvent.click(screen.getByRole('button', { name: /IBAN'ı kopyala/ }));
      expect(writeText).toHaveBeenCalledWith(IBAN);
    } finally {
      if (original) Object.defineProperty(navigator, 'clipboard', original);
      else Reflect.deleteProperty(navigator, 'clipboard');
    }
  });

  it.each([
    ['ACTIVE', 'Aktif'],
    ['FROZEN', 'Bloke'],
    ['PENDING_OTP', 'Onay bekliyor'],
    ['FAILED', 'Başarısız'],
  ] as const)('StatusChip %s → "%s" (etiket yazılı, renk tek başına anlam taşımaz)', (s, label) => {
    render(<StatusChip status={s} />);
    expect(screen.getByText(label)).toBeInTheDocument();
  });

  it('PageHeader: tek h1, açıklama, eylemler ve geri linki', () => {
    render(
      <MemoryRouter>
        <PageHeader
          title="Para Transferi"
          description="açıklama"
          back={{ to: '/accounts', label: 'Hesaplarım' }}
          actions={<button type="button">Eylem</button>}
        />
      </MemoryRouter>,
    );
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);
    expect(screen.getByRole('link', { name: 'Hesaplarım' })).toHaveAttribute('href', '/accounts');
    expect(screen.getByRole('button', { name: 'Eylem' })).toBeInTheDocument();
  });

  it('ErrorState: ProblemDetail mesajı, role=alert, Tekrar dene', async () => {
    const onRetry = vi.fn();
    render(
      <ErrorState
        title="Hesaplar alınamadı"
        error={new ApiError(503, { title: 'Bakımda' })}
        onRetry={onRetry}
      />,
    );
    expect(screen.getByRole('alert')).toHaveTextContent('Hesaplar alınamadı: Bakımda');
    await userEvent.click(screen.getByRole('button', { name: 'Tekrar dene' }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it('ErrorState: uygulama hatası değilse teknik ayrıntı göstermez', () => {
    render(<ErrorState error={new TypeError('x is undefined')} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Beklenmeyen bir hata oluştu.');
    expect(screen.getByRole('alert')).not.toHaveTextContent('undefined');
  });

  it('EmptyState: başlık, açıklama, eylem (hata değil: role=alert yok)', () => {
    render(
      <EmptyState
        icon={SearchX}
        title="Bu aralıkta işlem yok."
        description="Tarih aralığını genişlet."
        action={<button type="button">Son 90 gün</button>}
      />,
    );
    expect(screen.getByText('Bu aralıkta işlem yok.')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Son 90 gün' })).toBeInTheDocument();
  });
});
