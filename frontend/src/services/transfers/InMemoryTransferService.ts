import {
  TransferSchema,
  type CreateTransferRequest,
  type OtpCode,
  type Transfer,
} from '../../domain/transfer';
import { ApiError } from '../http/errors';
import type { DownloadedFile } from '../http/HttpClient';
import { delay } from '../mock/delay';
import type { TransferService } from './TransferService';

/** Gün 17: mock modunda SMS yok; kod her zaman bu (geliştirici ekranda deneyebilsin). */
export const MOCK_OTP_CODE = '123456';
const OTP_SECONDS = 180;
const MAX_ATTEMPTS = 3;
/** Kuruş cinsinden 10.000,00: üstü OTP ister (backend: OtpPolicy) */
const OTP_THRESHOLD_CENTS = 1_000_000n;

const cents = (amount: string): bigint => {
  const [int = '0', frac = ''] = amount.split('.');
  return BigInt(int + frac.padEnd(2, '0').slice(0, 2));
};

/**
 * Sahte transfer servisi. Backend'deki idempotency davranışını taklit eder:
 * aynı anahtarla gelen ikinci istek yeni transfer oluşturmaz, ilkini döner.
 * (Bakiyeleri değiştirmez; o iş backend'in transaction'ı içinde yapılır.)
 * Gün 17: 10.000 TL üstü PENDING_OTP; onay kodu {@link MOCK_OTP_CODE}, 3 hatada CANCELLED.
 */
export class InMemoryTransferService implements TransferService {
  readonly #byId = new Map<string, Transfer>();
  readonly #byIdempotencyKey = new Map<string, Transfer>();
  readonly #wrong = new Map<string, number>();
  readonly #latencyMs: number;

  constructor(options: { latencyMs?: number } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
  }

  async create(request: CreateTransferRequest, idempotencyKey: string): Promise<Transfer> {
    await delay(this.#latencyMs);

    const existing = this.#byIdempotencyKey.get(idempotencyKey);
    if (existing) return existing;

    const needsOtp = cents(request.amount.amount) > OTP_THRESHOLD_CENTS;
    const transfer = TransferSchema.parse({
      id: crypto.randomUUID(),
      fromIban: request.fromIban,
      toIban: request.toIban,
      amount: request.amount,
      status: needsOtp ? 'PENDING_OTP' : 'COMPLETED',
      createdAt: new Date().toISOString(),
      ...(needsOtp ? { otpExpiresInSeconds: OTP_SECONDS, otpRemainingAttempts: MAX_ATTEMPTS } : {}),
    });
    this.#byId.set(transfer.id, transfer);
    this.#byIdempotencyKey.set(idempotencyKey, transfer);
    return transfer;
  }

  async getById(id: string, signal?: AbortSignal): Promise<Transfer> {
    await delay(this.#latencyMs, signal);
    const transfer = this.#byId.get(id);
    if (!transfer) throw new ApiError(404, { title: 'Transfer bulunamadı' });
    return transfer;
  }

  async confirm(id: string, code: OtpCode): Promise<Transfer> {
    const transfer = await this.getById(id);
    if (transfer.status === 'COMPLETED') return transfer;
    if (transfer.status === 'CANCELLED') throw cancelled();
    if (code !== MOCK_OTP_CODE) {
      const wrong = (this.#wrong.get(id) ?? 0) + 1;
      this.#wrong.set(id, wrong);
      if (wrong >= MAX_ATTEMPTS) {
        this.#byId.set(id, { ...transfer, status: 'CANCELLED' });
        throw cancelled();
      }
      throw new ApiError(422, {
        title: 'Onay kodu hatalı',
        code: 'OTP_INVALID',
        remainingAttempts: MAX_ATTEMPTS - wrong,
      });
    }
    const done = TransferSchema.parse({ ...stripOtp(transfer), status: 'COMPLETED' });
    this.#byId.set(id, done);
    return done;
  }

  async resendOtp(id: string): Promise<Transfer> {
    const transfer = await this.getById(id);
    if (transfer.status !== 'PENDING_OTP') throw cancelled();
    return {
      ...transfer,
      otpExpiresInSeconds: OTP_SECONDS,
      otpRemainingAttempts: MAX_ATTEMPTS - (this.#wrong.get(id) ?? 0),
    };
  }

  async downloadReceipt(id: string): Promise<DownloadedFile> {
    const transfer = await this.getById(id);
    const text = `SecureBank dekont\nTransfer: ${transfer.id}\nTutar: ${transfer.amount.amount} ${transfer.amount.currency}`;
    return {
      blob: new Blob([text], { type: 'text/plain' }),
      fileName: `dekont-${transfer.id}.txt`,
      contentType: 'text/plain',
    };
  }
}

function stripOtp(transfer: Transfer): Transfer {
  const rest = { ...transfer };
  delete rest.otpExpiresInSeconds;
  delete rest.otpRemainingAttempts;
  return rest;
}

function cancelled(): ApiError {
  return new ApiError(409, {
    title: 'Transfer iptal edildi',
    code: 'TRANSFER_CANCELLED',
    cancelReason: 'WRONG_CODE',
    detail: '3 kez hatalı kod girildiği için transfer iptal edildi. Para hesabınızdan çıkmadı.',
  });
}
