import { describe, expect, it } from 'vitest';
import { maskIban } from './format';

describe('maskIban', () => {
  it('ilk 4 ve son 4 karakteri gösterir, arayı maskeler', () => {
    expect(maskIban('TR330006100519786457841326')).toBe('TR33 **** **** **** **** **** 1326');
  });

  it('boşluklu ve küçük harfli girdiyi normalize eder', () => {
    expect(maskIban('tr33 0006 1005 1978 6457 8413 26')).toBe('TR33 **** **** **** **** **** 1326');
  });
});
