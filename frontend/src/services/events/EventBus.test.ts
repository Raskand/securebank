import { describe, expect, it, vi } from 'vitest';
import { EventBus, type AppEventMap } from './EventBus';

describe('EventBus', () => {
  it('abonelere tipli veri iletir, abonelikten çıkınca iletmez', () => {
    const bus = new EventBus<AppEventMap>();
    const listener = vi.fn();
    const off = bus.on('notify', listener);

    bus.emit('notify', { severity: 'info', message: 'merhaba' });
    off();
    bus.emit('notify', { severity: 'info', message: 'tekrar' });

    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenCalledWith({ severity: 'info', message: 'merhaba' });
  });
});
