import { describe, expect, it } from 'vitest';
import {
  CircularDependencyError,
  ServiceContainer,
  ServiceNotRegisteredError,
} from './ServiceContainer';
import { createToken } from './token';

interface Clock {
  now(): number;
}
const ClockToken = createToken<Clock>('Clock');
const GreeterToken = createToken<{ greet(): string }>('Greeter');

describe('ServiceContainer', () => {
  it('singleton: her resolve aynı örneği döner', () => {
    const c = new ServiceContainer().register(ClockToken, () => ({ now: () => 1 }));
    expect(c.resolve(ClockToken)).toBe(c.resolve(ClockToken));
  });

  it('transient: her resolve yeni örnek üretir', () => {
    const c = new ServiceContainer().register(ClockToken, () => ({ now: () => 1 }), {
      lifetime: 'transient',
    });
    expect(c.resolve(ClockToken)).not.toBe(c.resolve(ClockToken));
  });

  it('factory bağımlılıklarını resolver üzerinden alır', () => {
    const c = new ServiceContainer()
      .registerValue(ClockToken, { now: () => 42 })
      .register(GreeterToken, (r) => ({
        greet: () => `saat ${String(r.resolve(ClockToken).now())}`,
      }));
    expect(c.resolve(GreeterToken).greet()).toBe('saat 42');
  });

  it('kayıtsız servis anlaşılır bir hata verir', () => {
    expect(() => new ServiceContainer().resolve(ClockToken)).toThrow(ServiceNotRegisteredError);
    expect(() => new ServiceContainer().resolve(ClockToken)).toThrow('Servis kayıtlı değil: Clock');
  });

  it('döngüsel bağımlılığı yolu ile birlikte raporlar', () => {
    const A = createToken<unknown>('A');
    const B = createToken<unknown>('B');
    const c = new ServiceContainer()
      .register(A, (r) => r.resolve(B))
      .register(B, (r) => r.resolve(A));
    expect(() => c.resolve(A)).toThrow(CircularDependencyError);
    expect(() => c.resolve(A)).toThrow('A → B → A');
  });

  it('scope: kendi kaydı öncelikli, yoksa üst container’a sorar', () => {
    const root = new ServiceContainer()
      .registerValue(ClockToken, { now: () => 1 })
      .registerValue(GreeterToken, { greet: () => 'kök' });
    const scope = root.createScope().registerValue(GreeterToken, { greet: () => 'test' });

    expect(scope.resolve(GreeterToken).greet()).toBe('test');
    expect(scope.resolve(ClockToken).now()).toBe(1);
    expect(root.resolve(GreeterToken).greet()).toBe('kök');
  });
});
