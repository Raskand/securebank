import { delay, http, HttpResponse, type HttpResponseResolver } from 'msw';
import { AccountSchema, OpenAccountRequestSchema, type Account } from '../domain/account';
import { RegisterRequestSchema } from '../domain/auth';
import { passwordViolations } from '../domain/passwordPolicy';
import { IbanSchema } from '../domain/iban';
import { TransactionSchema, TransactionSortFieldSchema } from '../domain/transaction';
import { TransferSchema } from '../domain/transfer';
import type { ProblemDetail } from '../services/http/errors';
import { seedUsers } from './data';
import { maskIban } from '../shared/lib/format';
import { db } from './db';
import { summarize } from './summary';
import { buildStatement } from './statement';
import { fromCents, toCents } from './decimal';
import { generateTrIban } from './iban';
import { pageTransactions } from './transactionPage';
import { buildFxBoard, buildStockBoard } from './market';
import { mockSession } from './session';
import { computeLimits, computeMonthlySummary, istanbulToday } from './limits';

/**
 * Sahte backend (MSW). Gerçek Spring Boot API'sinin sözleşmesini taklit eder: aynı yollar, aynı JSON,
 * hatalarda aynı ProblemDetail gövdesi. `*` ön eki: hem tarayıcıdaki `/api` hem testteki `http://localhost/api` eşleşir.
 */
const API = '*/api';

/** Tutarı bu değerin üstündeki transferler OTP ister (Gün 17'de backend'e gelecek kuralın taklidi). */
export const OTP_THRESHOLD = '10000.00';

export function problem(status: number, title: string, extra: Partial<ProblemDetail> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title, status, ...extra } satisfies ProblemDetail,
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

function findAccount(raw: string | readonly string[] | undefined): Account | undefined {
  const parsed = IbanSchema.safeParse(typeof raw === 'string' ? raw : '');
  return parsed.success ? db.accounts.find((a) => a.iban === parsed.data) : undefined;
}

// detail'de maskeli IBAN: backend'deki kural (Gün 1) sahte backend'de de geçerli; tam IBAN yanıtlara/log'a yansımaz.
const notFound = (iban: unknown) =>
  problem(404, 'Hesap bulunamadı', {
    code: 'ACCOUNT_NOT_FOUND',
    detail: `Hesap bulunamadı: ${maskIban(typeof iban === 'string' ? iban : '')}`,
  });

/**
 * Sahte kimlik doğrulama. `mockAuth.enforced` açıkken Authorization'sız istekler 401 alır; böylece 401 → refresh →
 * tekrar akışı (interceptor'lar) MSW üzerinden uçtan uca sınanır. Login ekranı Gün 13'te gelene kadar uygulamada KAPALI
 * (yoksa her sayfa login'e düşerdi); testler açar. Gerçek backend'de bu iş Spring Security filtresinin.
 */
export const mockAuth = {
  enforced: false,
  /**
   * Geçerli access token'lar (login ve refresh ekler). Önceden `Bearer ` önekli HER token kabul ediliyordu; "süresi dolmuş
   * token" senaryosu kurulamıyordu (Gün 2 denetimi). Test `validTokens.clear()` ile tüm token'ların süresini doldurur.
   */
  validTokens: new Set<string>(),
  /** Gün 13: kayıt olan kullanıcılar (seed'e ek) ve brute-force sayaçları (backend: Redis). */
  registeredUsers: [] as { id: string; username: string; role: 'CUSTOMER'; password: string }[],
  loginFailures: new Map<string, { count: number; lockedUntil: number }>(),
  /** Gün 15: çıkışta backend'e gidildi mi (testler sayar) */
  logoutCalls: 0,
};

/** Backend ile aynı: 5 hatalı deneme → 15 dk kilit. */
const MAX_LOGIN_FAILURES = 5;
const LOCK_MS = 15 * 60 * 1000;

function requireAuth(resolver: HttpResponseResolver): HttpResponseResolver {
  return (info) => {
    if (mockAuth.enforced) {
      const header = info.request.headers.get('Authorization') ?? '';
      const token = header.startsWith('Bearer ') ? header.slice('Bearer '.length) : '';
      if (!mockAuth.validTokens.has(token)) {
        return problem(401, 'Kimlik doğrulama gerekli', { code: 'UNAUTHORIZED' });
      }
    }
    return resolver(info);
  };
}

const getAccount: HttpResponseResolver = ({ params }) => {
  const account = findAccount(params.iban);
  return account ? HttpResponse.json(account) : notFound(params.iban);
};

const getStatement: HttpResponseResolver = ({ params, request }) => {
  const account = findAccount(params.iban);
  if (!account) return notFound(params.iban);
  const url = new URL(request.url);
  const from = url.searchParams.get('from') ?? '';
  const to = url.searchParams.get('to') ?? '';
  const isDate = (d: string) => /^\d{4}-\d{2}-\d{2}$/.test(d);
  if (!isDate(from) || !isDate(to))
    return problem(400, 'from ve to YYYY-MM-DD olmalı', { code: 'INVALID_DATE_RANGE' });
  if (from > to)
    return problem(400, 'Başlangıç tarihi bitişten sonra olamaz', { code: 'INVALID_DATE_RANGE' });
  return HttpResponse.json(buildStatement(account, db.transactions, { from, to }));
};

/** Gün 11: sayfalı hareketler (page/size/sort, backend'deki beyaz liste ve 100 sınırıyla). */
const listTransactions: HttpResponseResolver = ({ params, request }) => {
  const account = findAccount(params.iban);
  if (!account) return notFound(params.iban);
  const url = new URL(request.url);
  const page = Number(url.searchParams.get('page') ?? '0');
  const size = Number(url.searchParams.get('size') ?? '20');
  const [field = 'createdAt', direction = 'asc'] = (
    url.searchParams.get('sort') ?? 'createdAt,desc'
  ).split(',');
  const sortField = TransactionSortFieldSchema.safeParse(field);
  if (
    !Number.isInteger(page) ||
    page < 0 ||
    !Number.isInteger(size) ||
    size < 1 ||
    size > 100 ||
    !sortField.success ||
    (direction !== 'asc' && direction !== 'desc')
  ) {
    return problem(400, 'Geçersiz istek', { code: 'INVALID_PAGE_REQUEST' });
  }
  return HttpResponse.json(
    pageTransactions(account, db.transactions, {
      from: url.searchParams.get('from') ?? undefined,
      to: url.searchParams.get('to') ?? undefined,
      page,
      size,
      sort: { field: sortField.data, direction },
    }),
  );
};

interface TransferBody {
  fromIban?: string;
  toIban?: string;
  amount?: { amount?: string; currency?: string };
  description?: string;
}

const createTransfer: HttpResponseResolver = async ({ request }) => {
  const key = request.headers.get('Idempotency-Key');
  if (!key)
    return problem(400, 'Idempotency-Key header zorunlu', { code: 'IDEMPOTENCY_KEY_REQUIRED' });

  const body = (await request.json()) as TransferBody;
  // Parmak izi gövdenin TÜM alanlarını kapsar (Gün 2 denetimi): description farklıysa da 422.
  // Sabit anahtar sırası: JSON.stringify sırası nesne oluşturma sırasına bağlı, kanonik olsun.
  const fingerprint = JSON.stringify({
    fromIban: body.fromIban,
    toIban: body.toIban,
    amount: body.amount?.amount,
    currency: body.amount?.currency,
    description: body.description ?? null,
  });

  // Aynı anahtarla tekrar gelen istek: işlem TEKRAR yapılmaz, ilk yanıt aynen döner.
  // Ama aynı anahtar FARKLI gövdeyle geldiyse bu bir istemci hatasıdır (Stripe modeli): 422.
  const previous = db.idempotency.get(key);
  if (previous) {
    if (previous.fingerprint !== fingerprint) {
      return problem(422, 'Bu Idempotency-Key farklı bir istekle kullanılmış', {
        code: 'IDEMPOTENCY_KEY_REUSED',
      });
    }
    return HttpResponse.json(previous.body as Record<string, unknown>, { status: previous.status });
  }
  const from = findAccount(body.fromIban);
  const to = findAccount(body.toIban);
  const amount = body.amount?.amount ?? '';

  const fail = (status: number, title: string, code: string, field?: string) => {
    const res = {
      type: 'about:blank',
      title,
      status,
      code,
      detail: title,
      ...(field ? { errors: { [field]: [title] } } : {}),
    };
    db.idempotency.set(key, { status, body: res, fingerprint });
    return HttpResponse.json(res, {
      status,
      headers: { 'Content-Type': 'application/problem+json' },
    });
  };

  if (!/^(0|[1-9]\d*)(\.\d{1,2})?$/.test(amount) || toCents(amount) <= 0n)
    return fail(400, 'Tutar sıfırdan büyük olmalı', 'INVALID_AMOUNT', 'amount');
  if (!from) return fail(404, 'Gönderen hesap bulunamadı', 'ACCOUNT_NOT_FOUND', 'fromIban');
  // Not: başka bankadaki alıcılar (seed'deki ELIF, MARKET) da kabul edilir; sadece bizim hesaplarımızın bakiyesi değişir.
  if (!IbanSchema.safeParse(body.toIban).success)
    return fail(400, 'Geçersiz alıcı IBAN', 'INVALID_IBAN', 'toIban');
  const toIban = IbanSchema.parse(body.toIban);
  if (from.iban === toIban)
    return fail(422, 'Aynı hesaba transfer yapılamaz', 'SAME_ACCOUNT', 'toIban');
  if (body.amount?.currency !== from.currency || (to && to.currency !== from.currency))
    return fail(422, 'Para birimleri uyuşmuyor', 'CURRENCY_MISMATCH', 'amount');
  if (from.status !== 'ACTIVE' || (to && to.status !== 'ACTIVE'))
    return fail(423, 'Hesap işleme kapalı', 'ACCOUNT_NOT_ACTIVE', 'fromIban');
  if (toCents(from.balance.amount) < toCents(amount))
    return fail(409, 'Yetersiz bakiye', 'INSUFFICIENT_BALANCE', 'amount');
  // Gün 12: günlük limit (backend: fn_daily_transfer_total, satır kilidi altında)
  const limits = computeLimits(from, db.transactions);
  if (toCents(amount) > toCents(limits.remainingToday.amount))
    return fail(
      422,
      `Günlük transfer limiti aşılıyor: bugün kalan ${limits.remainingToday.amount} ${from.currency}`,
      'DAILY_LIMIT_EXCEEDED',
      'amount',
    );

  const needsOtp = toCents(amount) >= toCents(OTP_THRESHOLD);
  const transfer = TransferSchema.parse({
    id: crypto.randomUUID(),
    fromIban: from.iban,
    toIban,
    amount: { amount, currency: from.currency },
    status: needsOtp ? 'PENDING_OTP' : 'COMPLETED',
    createdAt: new Date().toISOString(),
  });

  if (!needsOtp) {
    // "Backend transaction'ı": iki hesap birlikte güncellenir
    replaceAccount(from, fromCents(toCents(from.balance.amount) - toCents(amount)));
    if (to) replaceAccount(to, fromCents(toCents(to.balance.amount) + toCents(amount)));
    db.transactions.push(
      TransactionSchema.parse({
        id: transfer.id,
        fromIban: from.iban,
        toIban,
        amount: transfer.amount,
        status: 'COMPLETED',
        createdAt: transfer.createdAt,
        description: body.description,
      }),
    );
  }
  db.transfers.set(transfer.id, transfer);
  db.idempotency.set(key, { status: 201, body: transfer, fingerprint });
  return HttpResponse.json(transfer, { status: 201 });
};

function replaceAccount(account: Account, newAmount: string): void {
  const updated = AccountSchema.parse({
    ...account,
    balance: { ...account.balance, amount: newAmount },
  });
  db.accounts = db.accounts.map((a) => (a.id === account.id ? updated : a));
}

/**
 * Gün 8: POST /accounts → 201 + Location. Geçersiz gövde → 400 ProblemDetail + alan hataları (`errors`),
 * Spring'in MethodArgumentNotValidException → ProblemDetail eşlemesinin (Gün 9) taklidi.
 */
const openAccount: HttpResponseResolver = async ({ request }) => {
  const parsed = OpenAccountRequestSchema.safeParse(await request.json().catch(() => null));
  if (!parsed.success) {
    return problem(400, 'Doğrulama hatası', {
      code: 'VALIDATION_FAILED',
      detail: 'İstekte geçersiz alanlar var.',
      errors: { currency: ['Desteklenen bir para birimi seç (TRY, USD, EUR).'] },
    });
  }
  const account = AccountSchema.parse({
    id: crypto.randomUUID(),
    iban: generateTrIban(),
    ownerName: db.accounts[0]?.ownerName ?? 'Aras Kandemir',
    currency: parsed.data.currency,
    balance: { amount: '0.00', currency: parsed.data.currency },
    status: 'ACTIVE',
  });
  db.accounts = [...db.accounts, account];
  return HttpResponse.json(account, {
    status: 201,
    headers: { Location: `/api/accounts/${account.iban}` },
  });
};

/** Gün 12: limit durumu ve aylık özet (backend: DB fonksiyonu ve procedure). */
const getLimits: HttpResponseResolver = ({ params }) => {
  const account = findAccount(params.iban);
  return account
    ? HttpResponse.json(computeLimits(account, db.transactions))
    : notFound(params.iban);
};

const getMonthlySummary: HttpResponseResolver = ({ params, request }) => {
  const account = findAccount(params.iban);
  if (!account) return notFound(params.iban);
  const month = new URL(request.url).searchParams.get('month') ?? istanbulToday().slice(0, 7);
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(month))
    return problem(400, 'Geçersiz ay', { code: 'HTTP_400' });
  return HttpResponse.json(computeMonthlySummary(account, db.transactions, month));
};

const getTransfer: HttpResponseResolver = ({ params }) => {
  const transfer = db.transfers.get(String(params.id));
  return transfer
    ? HttpResponse.json(transfer)
    : problem(404, 'Transfer bulunamadı', { code: 'TRANSFER_NOT_FOUND' });
};

/** Gün 15 fix: eşzamanlı refresh sayısı (rotasyon yarışı taklidi) */
let refreshesInFlight = 0;

export const handlers = [
  http.get(
    `${API}/accounts`,
    requireAuth(() => HttpResponse.json(db.accounts)),
  ),
  // :iban'dan ÖNCE: yoksa 'summary' bir IBAN sanılır
  http.get(
    `${API}/accounts/summary`,
    requireAuth(() => HttpResponse.json(summarize(db.accounts))),
  ),
  http.post(`${API}/accounts`, requireAuth(openAccount)),
  http.get(`${API}/accounts/:iban`, requireAuth(getAccount)),
  http.get(`${API}/accounts/:iban/transactions`, requireAuth(listTransactions)),
  http.get(`${API}/accounts/:iban/statement`, requireAuth(getStatement)),
  http.get(`${API}/accounts/:iban/limits`, requireAuth(getLimits)),
  http.get(`${API}/accounts/:iban/monthly-summary`, requireAuth(getMonthlySummary)),
  // ui-refactors-2: piyasa verisi (backend: saatlik toplanır, DB'den okunur)
  http.get(
    `${API}/markets/fx`,
    requireAuth(() => HttpResponse.json(buildFxBoard())),
  ),
  http.get(
    `${API}/markets/stocks`,
    requireAuth(() => HttpResponse.json(buildStockBoard())),
  ),
  http.post(`${API}/transfers`, requireAuth(createTransfer)),
  http.get(`${API}/transfers/:id`, requireAuth(getTransfer)),

  // Gün 13: backend'deki kayıt kuralları (şifre politikası, benzersiz ad) ve brute-force kilidi
  http.post(`${API}/auth/register`, async ({ request }) => {
    const parsed = RegisterRequestSchema.safeParse(await request.json().catch(() => null));
    if (!parsed.success) {
      return problem(400, 'Doğrulama hatası', {
        code: 'VALIDATION_FAILED',
        errors: { username: ['3–50 karakter; harf, rakam, nokta, tire, alt çizgi'] },
      });
    }
    const username = parsed.data.username.toLowerCase();
    const violations = passwordViolations(parsed.data.password, username);
    if (violations.length > 0) {
      return problem(400, 'Geçersiz istek', {
        code: 'WEAK_PASSWORD',
        detail: 'Şifre politikaya uymuyor.',
        errors: { password: violations },
      });
    }
    if ([...seedUsers, ...mockAuth.registeredUsers].some((u) => u.username === username)) {
      return problem(409, 'Çakışma', {
        code: 'USERNAME_TAKEN',
        detail: 'Bu kullanıcı adı kullanılamıyor.',
      });
    }
    const user = {
      id: crypto.randomUUID(),
      username,
      role: 'CUSTOMER' as const,
      password: parsed.data.password,
    };
    mockAuth.registeredUsers.push(user);
    return HttpResponse.json(
      { id: user.id, username: user.username, role: user.role },
      { status: 201, headers: { Location: '/api/auth/me' } },
    );
  }),
  http.post(`${API}/auth/login`, async ({ request }) => {
    const { username = '', password } = (await request.json()) as {
      username?: string;
      password?: string;
    };
    const name = username.trim().toLowerCase();
    const failures = mockAuth.loginFailures.get(name);
    if (failures && failures.count >= MAX_LOGIN_FAILURES && failures.lockedUntil > Date.now()) {
      const seconds = Math.ceil((failures.lockedUntil - Date.now()) / 1000);
      return HttpResponse.json(
        {
          title: 'Kilitli',
          status: 423,
          code: 'LOGIN_LOCKED',
          detail: 'Çok fazla hatalı deneme. Bir süre sonra tekrar dene.',
          retryAfterSeconds: seconds,
        } satisfies ProblemDetail,
        {
          status: 423,
          headers: { 'Content-Type': 'application/problem+json', 'Retry-After': String(seconds) },
        },
      );
    }
    const user = [...seedUsers, ...mockAuth.registeredUsers].find(
      (u) => u.username === name && u.password === password,
    );
    if (!user) {
      const count = (failures?.count ?? 0) + 1;
      mockAuth.loginFailures.set(name, {
        count,
        lockedUntil: failures?.lockedUntil ?? Date.now() + LOCK_MS,
      });
      // Kullanıcı yok ile şifre yanlış AYNI yanıt (backend gibi)
      return problem(401, 'Kimlik doğrulama gerekli', {
        code: 'INVALID_CREDENTIALS',
        detail: 'Kullanıcı adı veya şifre hatalı.',
      });
    }
    mockAuth.loginFailures.delete(name);
    mockSession.set({ id: user.id, username: user.username, role: user.role });
    const accessToken = `msw-token-${user.id}-${crypto.randomUUID()}`;
    mockAuth.validTokens.add(accessToken);
    return HttpResponse.json({
      accessToken,
      expiresIn: 900,
      user: { id: user.id, username: user.username, role: user.role },
    });
  }),
  // Gün 15: backend gibi CSRF başlığı zorunlu; oturum (refresh cookie'si) mockSession'da.
  // Gün 15 fix: ROTASYON taklidi. Backend refresh token'ı Lua ile atomik olarak tüketir (oku + sil): aynı cookie'yle AYNI ANDA gelen ikinci
  // istek 401 alır ve yanıtı cookie'yi siler. Burada da öyle: eşzamanlı ikinci istek kaybeder ve oturumu düşürür.
  // Böylece istemcideki çift refresh (StrictMode, iki sekme) testte görünür olur.
  http.post(`${API}/auth/refresh`, async ({ request }) => {
    if (request.headers.get('X-SecureBank-Refresh') !== '1') {
      return problem(400, 'Geçersiz istek', { code: 'HTTP_400' });
    }
    refreshesInFlight += 1;
    const loser = refreshesInFlight > 1;
    try {
      await delay(5);
      if (loser) {
        mockSession.set(null); // kaybedenin yanıtı cookie'yi siler (Set-Cookie Max-Age=0)
        return problem(401, 'Kimlik doğrulama gerekli', { code: 'REFRESH_INVALID' });
      }
    } finally {
      refreshesInFlight -= 1;
    }
    const session = mockSession.get();
    if (!session) {
      return problem(401, 'Kimlik doğrulama gerekli', {
        code: 'REFRESH_INVALID',
        detail: 'Oturumun sona erdi. Lütfen tekrar giriş yap.',
      });
    }
    const accessToken = `msw-token-${session.id}-${crypto.randomUUID()}`;
    mockAuth.validTokens.add(accessToken);
    return HttpResponse.json({ accessToken, expiresIn: 900, user: session });
  }),
  http.get(`${API}/auth/me`, () => {
    const session = mockSession.get();
    return session ? HttpResponse.json(session) : problem(401, 'Oturum yok');
  }),
  http.post(`${API}/auth/logout`, () => {
    mockSession.set(null);
    mockAuth.validTokens.clear();
    mockAuth.logoutCalls += 1;
    return new HttpResponse(null, { status: 204 });
  }),
  // Gün 15: yönetici uçları (backend: @PreAuthorize ADMIN)
  http.post(`${API}/admin/accounts/:iban/:action`, ({ params }) => {
    if (mockSession.get()?.role !== 'ADMIN') {
      return problem(403, 'Yetki yok', { code: 'FORBIDDEN', detail: 'Bu işlem için yetkin yok.' });
    }
    const account = findAccount(params.iban);
    if (!account) return notFound(params.iban);
    account.status = params.action === 'freeze' ? 'FROZEN' : 'ACTIVE';
    return HttpResponse.json(account);
  }),
];
