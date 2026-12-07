import { describe, expect, it } from 'vitest';
import { formatIban, maskIban } from './format';

describe('maskIban', () => {
  it('ilk 4 ve son 4 karakteri gösterir, arayı maskeler', () => {
    expect(maskIban('TR330006100519786457841326')).toBe('TR33 **** **** **** **** **** 1326');
  });

  it('boşluklu ve küçük harfli girdiyi normalize eder', () => {
    expect(maskIban('tr33 0006 1005 1978 6457 8413 26')).toBe('TR33 **** **** **** **** **** 1326');
  });
});

describe('formatIban', () => {
  it('4’lü gruplar halinde yazar, son grup kısa kalabilir', () => {
    expect(formatIban('TR330006100519786457841326')).toBe('TR33 0006 1005 1978 6457 8413 26');
  });

  it('boşluklu/küçük harfli girdiyi normalize eder', () => {
    expect(formatIban('tr33 0006100519786457841326')).toBe('TR33 0006 1005 1978 6457 8413 26');
  });
});
