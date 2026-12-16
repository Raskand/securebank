import { describe, expect, it } from 'vitest';
import { compareDecimal, parseUserAmount, toMinorUnits } from './decimal';

describe('toMinorUnits', () => {
  it.each([
    ['0', 0n],
    ['10', 1000n],
    ['10.5', 1050n],
    ['125430.75', 12543075n],
    ['90071992547409.93', 9007199254740993n], // number'da kesinlik kaybolurdu
  ])('%s → %s', (input, expected) => {
    expect(toMinorUnits(input)).toBe(expected);
  });

  it.each(['', '-1', '1.234', 'abc', '01'])('geçersiz: %s', (input) => {
    expect(toMinorUnits(input)).toBeNull();
  });
});

describe('parseUserAmount', () => {
  it.each([
    ['1250', '1250.00'],
    ['1250,5', '1250.50'],
    ['1.250,50', '1250.50'],
    ['12.345.678,9', '12345678.90'],
    ['1.250', '1250.00'],
    ['1250.75', '1250.75'],
    [' 007,1 ', '7.10'],
  ])('%s → %s', (input, expected) => {
    expect(parseUserAmount(input)).toBe(expected);
  });

  it.each(['', 'abc', '1,234', '12.345,6.7', '1.23,45', '-5', '1,'])('tanınmaz: %s', (input) => {
    expect(parseUserAmount(input)).toBeNull();
  });
});

describe('compareDecimal', () => {
  it.each([
    ['1.5', '1.50', 0],
    ['-1.25', '0.10', -1],
    ['-0.50', '-1.00', 1],
    ['10845.32', '9999.99', 1],
    ['14820000000', '9870000000', 1], // hacim: string sıralaması "9…" > "1…" derdi
    ['0.1662', '0.16625', -1],
  ])('%s ? %s → %i', (a, b, expected) => {
    expect(compareDecimal(a, b)).toBe(expected);
  });
});
