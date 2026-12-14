import { describe, expect, it } from 'vitest';
import { ConfigError, loadConfig } from './env';

describe('loadConfig', () => {
  it('geliştirmede varsayılan msw', () => {
    expect(loadConfig({}, undefined, true)).toEqual({
      apiMode: 'msw',
      apiBaseUrl: '/api',
      mockLatencyMs: 300,
      requestTimeoutMs: 15000,
    });
  });

  it('ÜRETİMDE varsayılan http (fail-closed): mod unutulursa sahte backend çalışmaz', () => {
    expect(loadConfig({}, { API_MODE: '' }, false).apiMode).toBe('http');
  });

  it.each(['msw', 'mock'])('ÜRETİMDE %s modu açıkça istense bile reddedilir', (mode) => {
    expect(() => loadConfig({}, { API_MODE: mode }, false)).toThrow(ConfigError);
  });

  it('runtime config (window.__APP_CONFIG__) build zamanı değerini ezer; boş değer ezmez', () => {
    const config = loadConfig(
      { VITE_API_MODE: 'mock', VITE_API_BASE_URL: '/api', MODE: 'production' },
      { API_MODE: 'http', API_BASE_URL: '' },
      true,
    );
    expect(config.apiMode).toBe('http');
    expect(config.apiBaseUrl).toBe('/api');
  });

  it('geçersiz değer açılışta anlaşılır hatayla patlar', () => {
    expect(() => loadConfig({ VITE_API_MODE: 'prod' }, undefined, true)).toThrow();
  });

  it.each([
    ['true', 'msw'],
    ['false', 'http'],
  ])('VITE_USE_MOCKS=%s → %s (Gün 8)', (value, mode) => {
    expect(loadConfig({ VITE_USE_MOCKS: value }, undefined, true).apiMode).toBe(mode);
  });

  it('API_MODE ile USE_MOCKS çelişirse açılışta hata', () => {
    expect(() =>
      loadConfig({ VITE_USE_MOCKS: 'false', VITE_API_MODE: 'msw' }, undefined, true),
    ).toThrow(ConfigError);
  });

  it('üretimde VITE_USE_MOCKS=true da reddedilir (fail-closed)', () => {
    expect(() => loadConfig({ VITE_USE_MOCKS: 'true' }, undefined, false)).toThrow(ConfigError);
  });
});
