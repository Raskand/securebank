/**
 * Tipli servis anahtarı (injection token).
 *
 * TS'de interface'ler derleme sonrası silinir; runtime'da "AccountService" diye bir şey yoktur.
 * Bu yüzden her servis için runtime'da var olan bir anahtar (Symbol) üretip, servisin TİPİNİ
 * bu anahtara "hayalet tip" (phantom type) olarak iliştiriyoruz:
 *
 *   const AccountServiceToken = createToken<AccountService>('AccountService');
 *   container.resolve(AccountServiceToken) // → AccountService (cast yok)
 *
 * Java/Spring karşılığı: bean adı + tipi. Spring bunu reflection ile yapar, biz token ile.
 */
declare const serviceType: unique symbol;

export interface Token<T> {
  readonly key: symbol;
  readonly description: string;
  /** Sadece tip taşır, runtime'da hiç atanmaz. */
  readonly [serviceType]?: T;
}

export function createToken<T>(description: string): Token<T> {
  return { key: Symbol(description), description };
}

/** Bir token'ın taşıdığı servis tipini çıkarır: ServiceOf<typeof AccountServiceToken> → AccountService */
export type ServiceOf<K> = K extends Token<infer T> ? T : never;
