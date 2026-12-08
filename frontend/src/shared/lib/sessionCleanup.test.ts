import { describe, expect, it, vi } from 'vitest';
import { registerSessionCleanup, runSessionCleanups } from './sessionCleanup';

describe('sessionCleanup (shared → feature bağımlılığı tersine çevrildi)', () => {
  it('kayıtlı kancalar çalışır; biri hata verse de diğerleri çalışır', () => {
    const first = vi.fn(() => {
      throw new Error('depo erişilemez');
    });
    const second = vi.fn();
    const off1 = registerSessionCleanup(first);
    const off2 = registerSessionCleanup(second);

    runSessionCleanups();

    expect(first).toHaveBeenCalledOnce();
    expect(second).toHaveBeenCalledOnce();
    off1();
    off2();
  });

  it('kaydı geri alınan kanca bir daha çalışmaz', () => {
    const cleanup = vi.fn();
    const off = registerSessionCleanup(cleanup);
    off();

    runSessionCleanups();

    expect(cleanup).not.toHaveBeenCalled();
  });
});
