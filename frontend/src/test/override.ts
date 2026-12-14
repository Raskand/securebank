/**
 * Testlerde gerçek bir servisin sadece bazı metotlarını değiştirir; diğerleri gerçek nesneye gider.
 * (Elle yazılmış stub nesneleri arayüze her metot eklendiğinde kırılıyordu: Gün 8, 11, 12.)
 * Metotlar gerçek nesneye bağlanır (`bind(target)`): `#private` alanlar Proxy üzerinden erişilemez.
 */
export function override<T extends object>(real: T, overrides: Partial<T>): T {
  return new Proxy(real, {
    get(target, prop, receiver) {
      if (Object.prototype.hasOwnProperty.call(overrides, prop)) {
        return (overrides as Record<PropertyKey, unknown>)[prop];
      }
      const value: unknown = Reflect.get(target, prop, receiver);
      return typeof value === 'function'
        ? (value as (...a: unknown[]) => unknown).bind(target)
        : value;
    },
  });
}
