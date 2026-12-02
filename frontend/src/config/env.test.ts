import { describe, expect, it } from 'vitest';
import { loadConfig } from './env';

describe('loadConfig', () => {
  it('hiçbir şey verilmezse güvenli varsayılanlar', () => {
    expect(loadConfig({}, undefined)).toEqual({
      apiMode: 'mock',
      apiBaseUrl: '/api',
      mockLatencyMs: 300,
      requestTimeoutMs: 15000,
    });
  });

  it('runtime config (window.__APP_CONFIG__) build zamanı değerini ezer; boş değer ezmez', () => {
    const config = loadConfig(
      { VITE_API_MODE: 'mock', VITE_API_BASE_URL: '/api', MODE: 'production' },
      { API_MODE: 'http', API_BASE_URL: '' },
    );
    expect(config.apiMode).toBe('http');
    expect(config.apiBaseUrl).toBe('/api');
  });

  it('geçersiz değer açılışta anlaşılır hatayla patlar', () => {
    expect(() => loadConfig({ VITE_API_MODE: 'prod' }, undefined)).toThrow();
  });
});
