import { describe, expect, it } from 'vitest';
import { IbanSchema } from '../domain/iban';
import { generateTrIban, isValidIbanChecksum } from './iban';

describe('generateTrIban', () => {
  it('26 karakter, TR, mod-97 kontrol hanesi geçerli', () => {
    for (let i = 0; i < 50; i++) {
      const iban = generateTrIban();
      expect(iban).toMatch(/^TR\d{24}$/);
      expect(isValidIbanChecksum(iban)).toBe(true);
      expect(IbanSchema.safeParse(iban).success).toBe(true);
    }
  });

  it('bilinen geçerli IBAN doğrulanır, tek hane değişince bozulur', () => {
    expect(isValidIbanChecksum('TR330006100519786457841326')).toBe(true);
    expect(isValidIbanChecksum('TR330006100519786457841327')).toBe(false);
  });
});
