import { QueryClient } from '@tanstack/react-query';
import { describe, expect, it } from 'vitest';
import {
  loadUncertainTransfer,
  saveUncertainTransfer,
} from '../../features/transfer/pendingTransferStore';
import { clearClientSession } from './clearClientSession';

describe('clearClientSession (çıkış / oturum düştü)', () => {
  it('sorgu önbelleğini ve belirsiz transfer kaydını temizler: sonraki kullanıcı devralmaz', () => {
    const queryClient = new QueryClient();
    queryClient.setQueryData(['accounts'], [{ iban: 'x' }]);
    saveUncertainTransfer({ key: 'k', digest: 'd'.repeat(64) });

    clearClientSession(queryClient);

    expect(queryClient.getQueryData(['accounts'])).toBeUndefined();
    expect(loadUncertainTransfer()).toBeNull();
  });

  it('bozuk depo kaydı yok sayılır (form açılışı patlamaz)', () => {
    sessionStorage.setItem('securebank.transfer.uncertain', '{bozuk');
    expect(loadUncertainTransfer()).toBeNull();
    sessionStorage.setItem('securebank.transfer.uncertain', JSON.stringify({ key: 1 }));
    expect(loadUncertainTransfer()).toBeNull();
  });
});
