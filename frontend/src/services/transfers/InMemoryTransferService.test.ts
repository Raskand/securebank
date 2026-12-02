import { describe, expect, it } from 'vitest';
import { CreateTransferRequestSchema } from '../../domain/transfer';
import { InMemoryTransferService } from './InMemoryTransferService';

const request = CreateTransferRequestSchema.parse({
  fromIban: 'TR330006100519786457841326',
  toIban: 'TR560001001234567890123456',
  amount: { amount: '150.00', currency: 'TRY' },
});

describe('InMemoryTransferService', () => {
  it('aynı idempotency key ile ikinci istek yeni transfer oluşturmaz', async () => {
    const service = new InMemoryTransferService();
    const first = await service.create(request, 'form-123');
    const retry = await service.create(request, 'form-123');
    const other = await service.create(request, 'form-456');

    expect(retry.id).toBe(first.id);
    expect(other.id).not.toBe(first.id);
  });

  it('gönderen ve alıcı aynıysa istek şemadan geçmez', () => {
    const result = CreateTransferRequestSchema.safeParse({
      ...request,
      toIban: request.fromIban,
    });
    expect(result.success).toBe(false);
  });
});
