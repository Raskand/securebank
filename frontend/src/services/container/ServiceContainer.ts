import type { Token } from './token';

/**
 * - singleton: ilk resolve'da üretilir, sonra hep aynı örnek döner (Spring'deki varsayılan scope).
 * - transient: her resolve'da yeni örnek (Spring'deki `prototype`).
 */
export type Lifetime = 'singleton' | 'transient';

/** Servislerin bağımlılıklarını çözebilmesi için factory'ye verilen arayüz. */
export interface Resolver {
  resolve<T>(token: Token<T>): T;
}

export type Factory<T> = (resolver: Resolver) => T;

export interface RegisterOptions {
  lifetime?: Lifetime | undefined;
}

interface Registration<T> {
  readonly factory: Factory<T>;
  readonly lifetime: Lifetime;
  instance?: { readonly value: T };
}

export class ServiceNotRegisteredError extends Error {
  override readonly name = 'ServiceNotRegisteredError';
  constructor(description: string) {
    super(`Servis kayıtlı değil: ${description}`);
  }
}

export class CircularDependencyError extends Error {
  override readonly name = 'CircularDependencyError';
  constructor(path: readonly string[]) {
    super(`Döngüsel bağımlılık: ${path.join(' → ')}`);
  }
}

/**
 * Küçük, tipli bir DI (dependency injection) container.
 *
 * Neden? Bileşenler "hesapları nereden alacağını" bilmesin; sadece AccountService arayüzünü bilsin.
 * Gerçek backend'e mi (HttpAccountService) yoksa sahte veriye mi (InMemoryAccountService) gidileceğine
 * tek bir yerde, container kurulurken karar verilir. Testlerde aynı yerden sahte servis verilir.
 */
export class ServiceContainer implements Resolver {
  readonly #registrations = new Map<symbol, Registration<unknown>>();
  readonly #parent: ServiceContainer | undefined;
  /** Şu an çözülmekte olan token'lar: döngüsel bağımlılığı yakalamak için. */
  readonly #resolving: Token<unknown>[] = [];

  constructor(parent?: ServiceContainer) {
    this.#parent = parent;
  }

  register<T>(token: Token<T>, factory: Factory<T>, options: RegisterOptions = {}): this {
    this.#registrations.set(token.key, { factory, lifetime: options.lifetime ?? 'singleton' });
    return this;
  }

  /** Hazır bir değeri (config, sahte servis) singleton olarak kaydeder. */
  registerValue<T>(token: Token<T>, value: T): this {
    this.#registrations.set(token.key, {
      factory: () => value,
      lifetime: 'singleton',
      instance: { value },
    });
    return this;
  }

  has(token: Token<unknown>): boolean {
    return this.#registrations.has(token.key) || (this.#parent?.has(token) ?? false);
  }

  resolve<T>(token: Token<T>): T {
    // Map tip parametresini key'e göre ayıramaz; register<T> ile aynı token'la yazıldığı için bu cast güvenli.
    const registration = this.#registrations.get(token.key) as Registration<T> | undefined;

    if (!registration) {
      if (this.#parent) return this.#parent.resolve(token);
      throw new ServiceNotRegisteredError(token.description);
    }

    if (registration.instance) return registration.instance.value;

    if (this.#resolving.some((t) => t.key === token.key)) {
      throw new CircularDependencyError([
        ...this.#resolving.map((t) => t.description),
        token.description,
      ]);
    }

    this.#resolving.push(token);
    try {
      const value = registration.factory(this);
      if (registration.lifetime === 'singleton') registration.instance = { value };
      return value;
    } finally {
      this.#resolving.pop();
    }
  }

  /**
   * Alt container: kendi kayıtları önce, bulamazsa üst container'a sorar.
   * Testte "her şey gerçek, sadece AccountService sahte" demek için kullanılır.
   */
  createScope(): ServiceContainer {
    return new ServiceContainer(this);
  }
}
