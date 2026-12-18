import { describe, expect, it, vi } from 'vitest';
import { ApiError, ContractError, NetworkError } from '../../services/http/errors';
import { applyFieldErrors, toastFor } from './apiErrors';

describe('toastFor (Gün 8: ProblemDetail → Snackbar)', () => {
  it.each([
    [404, 'Hesap bulunamadı: TR33 **** 1326'],
    [409, 'Çakışma oldu'],
    [423, 'Hesap kilitli'],
  ])('%i → ProblemDetail.detail', (status, detail) => {
    expect(toastFor(new ApiError(status, { detail }))?.message).toBe(detail);
  });

  it('429 → sabit, anlaşılır mesaj', () => {
    expect(toastFor(new ApiError(429, { detail: 'Rate limit: bucket=x' }))?.message).toMatch(
      /Çok fazla işlem denemesi, lütfen bir dakika bekleyin/,
    );
  });

  it.each([500, 502])('%i → iç ayrıntı sızmaz', (status) => {
    const toast = toastFor(new ApiError(status, { detail: 'NullPointerException at X' }));
    expect(toast).toEqual({
      severity: 'error',
      message: expect.stringMatching(/Sunucuda/) as string,
    });
  });

  it.each([401, 403, 503])('%i başka yerde ele alınıyor → bildirim yok', (status) => {
    expect(toastFor(new ApiError(status, {}))).toBeNull();
  });

  it('400 + alan hataları → yine de mesaj (forma eşlenemezse kaybolmasın; Gün 8 denetimi)', () => {
    expect(
      toastFor(
        new ApiError(400, { detail: 'İstekte geçersiz alanlar var.', errors: { x: ['y'] } }),
      ),
    ).toEqual({ severity: 'warning', message: 'İstekte geçersiz alanlar var.' });
  });

  it('ağ ve sözleşme hataları genel mesajla', () => {
    expect(toastFor(new NetworkError(new Error('x'), { timedOut: true }))?.message).toMatch(
      /zamanında/,
    );
    expect(toastFor(new ContractError('/accounts', []))?.message).toMatch(/Beklenmeyen/);
  });
});

describe('applyFieldErrors', () => {
  it('sadece formda olan alanları yazar, ilkine odaklanır', () => {
    const setError = vi.fn();
    const error = new ApiError(400, {
      errors: { amount: ['Pozitif olmalı'], ownerId: ['gizli alan'] },
    });

    expect(applyFieldErrors(error, setError, ['amount', 'toIban'])).toBe(true);
    expect(setError).toHaveBeenCalledTimes(1);
    expect(setError).toHaveBeenCalledWith(
      'amount',
      { type: 'server', message: 'Pozitif olmalı' },
      { shouldFocus: true },
    );
  });

  it('alan hatası yoksa false (çağıran genel mesaj gösterir)', () => {
    expect(applyFieldErrors(new ApiError(409, {}), vi.fn(), ['amount'])).toBe(false);
    expect(applyFieldErrors(new Error('x'), vi.fn(), ['amount'])).toBe(false);
  });
});
