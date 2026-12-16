import { describe, expect, it } from 'vitest';
import { ApiError } from '../http/errors';
import type { HttpClient } from '../http/HttpClient';
import { HttpAuthService } from './AuthService';
import { InMemoryTokenStore } from './TokenStore';

describe('HttpAuthService.logout', () => {
  // Gün 15 fix: önceki davranış (hata olsa da token silinir, çıkılmış sayılır) değişti. HttpOnly refresh cookie'sini
  // JS silemez; sunucu iptal etmediyse "çıktın" demek yanlış güvence verirdi. Oturum açık kalır, kullanıcı tekrar dener.
  it('sunucu hata verirse hata fırlatılır ve oturum (token) açık kalır', async () => {
    const http: HttpClient = {
      request: () => Promise.reject(new ApiError(500, {})),
      download: () => Promise.reject(new Error('kullanılmıyor')),
    };
    const tokens = new InMemoryTokenStore();
    tokens.set('abc');

    await expect(new HttpAuthService(http, tokens).logout()).rejects.toBeInstanceOf(ApiError);
    expect(tokens.get()).toBe('abc');
  });
});

describe('HttpAuthService.refresh (Gün 15 fix)', () => {
  const client = (error: Error): HttpClient => ({
    request: () => Promise.reject(error),
    download: () => Promise.reject(new Error('kullanılmıyor')),
  });

  it('401: oturum bitti → false, token silinir', async () => {
    const tokens = new InMemoryTokenStore();
    tokens.set('eski');
    await expect(
      new HttpAuthService(client(new ApiError(401, {})), tokens).refresh(),
    ).resolves.toBe(false);
    expect(tokens.get()).toBeNull();
  });

  it('5xx ya da ağ hatası: oturum bitti DEĞİL → hata fırlatılır, token durur', async () => {
    const tokens = new InMemoryTokenStore();
    tokens.set('eski');
    await expect(
      new HttpAuthService(client(new ApiError(503, {})), tokens).refresh(),
    ).rejects.toBeInstanceOf(ApiError);
    await expect(
      new HttpAuthService(client(new TypeError('Failed to fetch')), tokens).refresh(),
    ).rejects.toBeInstanceOf(TypeError);
    expect(tokens.get()).toBe('eski');
  });
});
