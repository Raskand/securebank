import type { Iban } from '../../domain/iban';

/**
 * Backend uç noktaları TEK YERDE (maistro-ui'deki ApiConstants'ın faydalı kısmı).
 * Fark: string anahtar sabitleri yerine tipli yol üreticileri. Parametreler encode edilir,
 * yanlış tipte parametre (ör. doğrulanmamış IBAN) derleme hatası verir.
 *
 * Backend karşılıkları (Spring): @RequestMapping("/accounts"), @GetMapping("/{iban}") ...
 */
const seg = (value: string) => encodeURIComponent(value);

export const Endpoints = {
  auth: {
    login: '/auth/login',
    logout: '/auth/logout',
    refresh: '/auth/refresh',
    me: '/auth/me',
  },
  accounts: {
    list: '/accounts',
    detail: (iban: Iban) => `/accounts/${seg(iban)}`,
  },
  transfers: {
    create: '/transfers',
    detail: (id: string) => `/transfers/${seg(id)}`,
    verifyOtp: (id: string) => `/transfers/${seg(id)}/otp`,
    receiptPdf: (id: string) => `/transfers/${seg(id)}/receipt.pdf`,
  },
} as const;

/** Bu ön ekle başlayan isteklerde 401 → refresh denenmez (sonsuz döngü olmasın). */
export const AUTH_PATH_PREFIX = '/auth/';
