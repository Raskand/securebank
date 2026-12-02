import { describe, expect, it } from 'vitest';
import { ApiError } from '../http/errors';
import type { HttpClient } from '../http/HttpClient';
import { HttpAuthService } from './AuthService';
import { InMemoryTokenStore } from './TokenStore';

describe('HttpAuthService.logout', () => {
  it('sunucu hata verse bile istemcideki token silinir', async () => {
    const http: HttpClient = {
      request: () => Promise.reject(new ApiError(500, {})),
      download: () => Promise.reject(new Error('kullanılmıyor')),
    };
    const tokens = new InMemoryTokenStore();
    tokens.set('abc');

    await expect(new HttpAuthService(http, tokens).logout()).rejects.toBeInstanceOf(ApiError);
    expect(tokens.get()).toBeNull();
  });
});
