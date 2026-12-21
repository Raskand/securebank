import { AccountListSchema, type Account } from '../domain/account';
import { TransactionListSchema, type Transaction } from '../domain/transaction';
import type { Transfer } from '../domain/transfer';
import { seedAccounts, seedTransactions } from './data';

/**
 * Sahte backend'in bellek içi "veritabanı". Seed şemalardan geçirilir: sahte veri sözleşmeye uymazsa
 * uygulama açılışta patlar. `reset()` testler arasında temiz başlangıç için.
 */
interface Db {
  accounts: Account[];
  transactions: Transaction[];
  transfers: Map<string, Transfer>;
  /** Idempotency-Key → ilk isteğin yanıtı (status + gövde) */
  idempotency: Map<string, { status: number; body: unknown; fingerprint: string }>;
  /** Gün 17: onay bekleyen transferlerin kodu (backend: Redis otp:<id>) */
  otp: Map<string, { code: string; wrong: number; sends: number; expiresAt: number }>;
  /** Gün 17: dakikalık transfer denemesi (backend: Redis rl:transfer:<kullanıcı>:<dakika>) */
  transferAttempts: number[];
  /** Gün 18: yönetici dondurma/açma gerekçeleri (backend: audit_logs) */
  adminReasons: { iban: string; action: string; reason: string }[];
}

function fresh(): Db {
  return {
    accounts: AccountListSchema.parse(seedAccounts),
    transactions: TransactionListSchema.parse(seedTransactions),
    transfers: new Map(),
    idempotency: new Map(),
    otp: new Map(),
    transferAttempts: [],
    adminReasons: [],
  };
}

export const db: Db = fresh();

export function resetDb(): void {
  Object.assign(db, fresh());
}
