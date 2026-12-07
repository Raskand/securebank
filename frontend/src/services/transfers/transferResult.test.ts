import { describe, expect, it } from 'vitest';
import { IBANS } from '../../mocks/data';
import { CreateTransferRequestSchema } from '../../domain/transfer';
import { InMemoryTokenStore } from '../auth/TokenStore';
import { ApiError } from '../http/errors';
import { FetchHttpClient } from '../http/FetchHttpClient';
import { authHeaderInterceptor } from '../http/interceptors';
import { HttpTransferService } from './TransferService';
import { toTransferResult } from './transferResult';

const service = () =>
  new HttpTransferService(
    new FetchHttpClient({
      baseUrl: 'http://localhost/api',
      interceptors: [authHeaderInterceptor(new InMemoryTokenStore())],
    }),
  );

const req = (amount: string, toIban: string = IBANS.ELIF) =>
  CreateTransferRequestSchema.parse({
    fromIban: IBANS.TRY,
    toIban,
    amount: { amount, currency: 'TRY' },
  });

describe('toTransferResult (ProblemDetail → TransferResult adaptörü)', () => {
  it('201 → SUCCESS', async () => {
    const result = await toTransferResult(service().create(req('10.00'), 'k1'));
    expect(result.outcome).toBe('SUCCESS');
  });

  it('409 INSUFFICIENT_BALANCE → FAILED, reason backend enum değeri', async () => {
    const result = await toTransferResult(service().create(req('999999.00'), 'k2'));
    expect(result).toMatchObject({ outcome: 'FAILED', reason: 'INSUFFICIENT_BALANCE' });
  });

  it('aynı anahtar FARKLI gövdeyle → 422 IDEMPOTENCY_KEY_REUSED (iş sonucu değil, hata olarak fırlar)', async () => {
    await service().create(req('10.00'), 'k3');
    const error = await toTransferResult(service().create(req('20.00'), 'k3')).catch(
      (e: unknown) => e,
    );
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 422, problem: { code: 'IDEMPOTENCY_KEY_REUSED' } });
  });

  it('aynı anahtar AYNI gövdeyle → ilk yanıt, para ikinci kez gitmez', async () => {
    const first = await service().create(req('10.00'), 'k4');
    const again = await service().create(req('10.00'), 'k4');
    expect(again.id).toBe(first.id);
  });

  it('aynı anahtar, sadece AÇIKLAMA farklı → yine 422 (parmak izi tüm gövdeyi kapsar)', async () => {
    const base = req('10.00');
    await service().create({ ...base, description: 'Kira' }, 'k5');
    const error = await service()
      .create({ ...base, description: 'Aidat' }, 'k5')
      .catch((e: unknown) => e);
    expect(error).toMatchObject({ status: 422, problem: { code: 'IDEMPOTENCY_KEY_REUSED' } });
  });
});
