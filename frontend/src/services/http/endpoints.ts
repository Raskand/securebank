import type { Iban } from '../../domain/iban';

/**
 * Backend uç noktaları TEK YERDE (maistro-ui'deki ApiConstants'ın faydalı kısmı).
 * Fark: string anahtar sabitleri yerine tipli yol üreticileri. Parametreler encode edilir,
 * yanlış tipte parametre (ör. doğrulanmamış IBAN) derleme hatası verir.
 *
 * Backend karşılıkları (Spring): @RequestMapping("/accounts"), @GetMapping("/{iban}") ...
 */
const seg = (value: string) => encodeURIComponent(value);

/**
 * Gün 15: refresh uç noktası cookie'yle çalıştığı için backend bu başlığı ister (CSRF: HTML formu özel başlık
 * ekleyemez, başka origin'den fetch CORS ön kontrolüne takılır). Değerin anlamı yok, varlığı yeterli.
 */
export const REFRESH_HEADER = { 'X-SecureBank-Refresh': '1' } as const;

export const Endpoints = {
  auth: {
    login: '/auth/login',
    /** Gün 13 */
    register: '/auth/register',
    logout: '/auth/logout',
    refresh: '/auth/refresh',
    me: '/auth/me',
  },
  accounts: {
    list: '/accounts',
    /** POST: hesap aç → 201 + Location */
    open: '/accounts',
    summary: '/accounts/summary',
    detail: (iban: Iban) => `/accounts/${seg(iban)}`,
    transactions: (iban: Iban) => `/accounts/${seg(iban)}/transactions`,
    statement: (iban: Iban) => `/accounts/${seg(iban)}/statement`,
    /** Gün 12 */
    limits: (iban: Iban) => `/accounts/${seg(iban)}/limits`,
    monthlySummary: (iban: Iban) => `/accounts/${seg(iban)}/monthly-summary`,
  },
  /** ui-refactors-2: saatlik toplanan piyasa verisi (backend DB'den okur) */
  /** Gün 15: yönetici (ADMIN) */
  admin: {
    accounts: '/admin/accounts',
    freeze: (iban: string) => `/admin/accounts/${encodeURIComponent(iban)}/freeze`,
    unfreeze: (iban: string) => `/admin/accounts/${encodeURIComponent(iban)}/unfreeze`,
  },
  markets: {
    fx: '/markets/fx',
    stocks: '/markets/stocks',
  },
  /** Gün 17: kur önizlemesi (backend SOAP kur servisi, 5 dk önbellek) */
  fx: {
    quote: '/fx/quote',
  },
  transfers: {
    create: '/transfers',
    detail: (id: string) => `/transfers/${seg(id)}`,
    /** Gün 17: SMS koduyla onay */
    confirm: (id: string) => `/transfers/${seg(id)}/confirm`,
    /** Gün 17: yeni kod gönder (en çok 3) */
    resendOtp: (id: string) => `/transfers/${seg(id)}/otp`,
    receiptPdf: (id: string) => `/transfers/${seg(id)}/receipt.pdf`,
  },
} as const;

/**
 * 401 alınca token yenileme DENENMEYECEK yollar.
 * - login: 401 = "şifre yanlış", yenilenecek oturum yok
 * - refresh: kendisi 401 verirse tekrar refresh = sonsuz döngü
 * - logout: zaten çıkılıyor
 * Önceden tüm '/auth/' ön eki muaftı; bu /auth/me'yi de kapsıyordu. Token bellekte olduğu için
 * F5 sonrası /auth/me 401 alıyor, refresh denenmiyor ve kullanıcı her yenilemede login'e düşüyordu.
 */
export const NO_REFRESH_PATHS: ReadonlySet<string> = new Set([
  Endpoints.auth.login,
  Endpoints.auth.register,
  Endpoints.auth.refresh,
  Endpoints.auth.logout,
]);
