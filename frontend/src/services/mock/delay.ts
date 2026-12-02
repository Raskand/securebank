/** Sahte servislerde ağ gecikmesini taklit eder; AbortSignal gelirse iptal olur. */
export function delay(ms: number, signal?: AbortSignal): Promise<void> {
  if (ms <= 0) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const timer = setTimeout(resolve, ms);
    signal?.addEventListener(
      'abort',
      () => {
        clearTimeout(timer);
        reject(signal.reason instanceof Error ? signal.reason : new Error('İstek iptal edildi'));
      },
      { once: true },
    );
  });
}
