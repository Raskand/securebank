import { http, HttpResponse, type HttpResponseResolver } from 'msw';
import { AccountSchema, type Account } from '../domain/account';
import { IbanSchema } from '../domain/iban';
import { TransactionSchema } from '../domain/transaction';
import { TransferSchema } from '../domain/transfer';
import type { ProblemDetail } from '../services/http/errors';
import { seedUsers } from './data';
import { db } from './db';
import { fromCents, toCents } from './decimal';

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

const notFound = (iban: unknown) =>
  problem(404, 'Hesap bulunamadı', {
    code: 'ACCOUNT_NOT_FOUND',
    detail: `Hesap bulunamadı: ${String(iban)}`,
  });

const getAccount: HttpResponseResolver = ({ params }) => {
  const account = findAccount(params.iban);
  return account ? HttpResponse.json(account) : notFound(params.iban);
};

const listTransactions: HttpResponseResolver = ({ params }) => {
  const account = findAccount(params.iban);
  if (!account) return notFound(params.iban);
  const list = db.transactions
    .filter((t) => t.fromIban === account.iban || t.toIban === account.iban)
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt)); // en yeni önce
  return HttpResponse.json(list);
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

  // Aynı anahtarla tekrar gelen istek: işlem TEKRAR yapılmaz, ilk yanıt aynen döner.
  const previous = db.idempotency.get(key);
  if (previous)
    return HttpResponse.json(previous.body as Record<string, unknown>, { status: previous.status });

  const body = (await request.json()) as TransferBody;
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
    db.idempotency.set(key, { status, body: res });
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
  db.idempotency.set(key, { status: 201, body: transfer });
  return HttpResponse.json(transfer, { status: 201 });
};

function replaceAccount(account: Account, newAmount: string): void {
  const updated = AccountSchema.parse({
    ...account,
    balance: { ...account.balance, amount: newAmount },
  });
  db.accounts = db.accounts.map((a) => (a.id === account.id ? updated : a));
}

const getTransfer: HttpResponseResolver = ({ params }) => {
  const transfer = db.transfers.get(String(params.id));
  return transfer
    ? HttpResponse.json(transfer)
    : problem(404, 'Transfer bulunamadı', { code: 'TRANSFER_NOT_FOUND' });
};

let session: (typeof seedUsers)[number] | null = null;

export const handlers = [
  http.get(`${API}/accounts`, () => HttpResponse.json(db.accounts)),
  http.get(`${API}/accounts/:iban`, getAccount),
  http.get(`${API}/accounts/:iban/transactions`, listTransactions),
  http.post(`${API}/transfers`, createTransfer),
  http.get(`${API}/transfers/:id`, getTransfer),

  http.post(`${API}/auth/login`, async ({ request }) => {
    const { username, password } = (await request.json()) as {
      username?: string;
      password?: string;
    };
    const user = seedUsers.find((u) => u.username === username && u.password === password);
    if (!user) return problem(401, 'Kullanıcı adı veya şifre hatalı', { code: 'BAD_CREDENTIALS' });
    session = user;
    return HttpResponse.json({
      accessToken: `msw-token-${user.id}`,
      expiresIn: 900,
      user: { id: user.id, username: user.username, role: user.role },
    });
  }),
  http.post(`${API}/auth/refresh`, () =>
    session
      ? HttpResponse.json({
          accessToken: `msw-token-${session.id}-${String(Date.now())}`,
          expiresIn: 900,
        })
      : problem(401, 'Oturum yok'),
  ),
  http.get(`${API}/auth/me`, () =>
    session
      ? HttpResponse.json({ id: session.id, username: session.username, role: session.role })
      : problem(401, 'Oturum yok'),
  ),
  http.post(`${API}/auth/logout`, () => {
    session = null;
    return new HttpResponse(null, { status: 204 });
  }),
];
