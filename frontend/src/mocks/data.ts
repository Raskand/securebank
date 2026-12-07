/**
 * Sahte backend'in başlangıç verisi (seed). Hem MSW handler'ları hem de InMemory servisler bunu kullanır:
 * tek kaynak, iki kullanım. Ham JSON biçiminde (backend'in döneceği şekilde); şemalardan geçirilerek kullanılır.
 */
export const OWNER_ID = '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b';

export const IBANS = {
  TRY: 'TR330006100519786457841326',
  USD: 'TR560001001234567890123456',
  EUR: 'TR120004600011888000012345',
  /** Başka bankadaki karşı taraflar */
  ELIF: 'TR640006200000000012345678',
  MARKET: 'TR710001500158007306611254',
  SALARY: 'TR980006400000011234567890',
} as const;

export const seedAccounts = [
  {
    id: '2f1c6c1e-3a52-4c8e-9a51-1f8d4a7c9b01',
    iban: IBANS.TRY,
    ownerName: 'Aras Kandemir',
    currency: 'TRY',
    balance: { amount: '125430.75', currency: 'TRY' },
    status: 'ACTIVE',
  },
  {
    id: '7b9e2d44-1c0f-4f7a-8e3b-6a2c5d9e0f12',
    iban: IBANS.USD,
    ownerName: 'Aras Kandemir',
    currency: 'USD',
    balance: { amount: '3200.00', currency: 'USD' },
    status: 'ACTIVE',
  },
  {
    id: 'c4a8f0b2-9d61-4e3c-b7a5-2e1f8c6d4a93',
    iban: IBANS.EUR,
    ownerName: 'Aras Kandemir',
    currency: 'EUR',
    balance: { amount: '0.00', currency: 'EUR' },
    status: 'FROZEN',
  },
] as const;

type SeedTx = readonly [
  id: string,
  from: string,
  to: string,
  amount: string,
  createdAt: string,
  description: string,
];

const TRY_TX: readonly SeedTx[] = [
  [
    '5d1f0a2e-0001-4a10-8b00-000000000001',
    IBANS.SALARY,
    IBANS.TRY,
    '85000.00',
    '2026-11-03T09:15:00Z',
    'Maaş',
  ],
  [
    '5d1f0a2e-0002-4a10-8b00-000000000002',
    IBANS.TRY,
    IBANS.MARKET,
    '1240.50',
    '2026-11-05T18:42:00Z',
    'Market',
  ],
  [
    '5d1f0a2e-0003-4a10-8b00-000000000003',
    IBANS.TRY,
    IBANS.ELIF,
    '2500.00',
    '2026-11-10T12:00:00Z',
    'Kira payı',
  ],
  [
    '5d1f0a2e-0004-4a10-8b00-000000000004',
    IBANS.ELIF,
    IBANS.TRY,
    '750.00',
    '2026-11-14T20:05:00Z',
    'Yemek',
  ],
  [
    '5d1f0a2e-0005-4a10-8b00-000000000005',
    IBANS.TRY,
    IBANS.MARKET,
    '389.90',
    '2026-11-18T17:30:00Z',
    'Market',
  ],
  [
    '5d1f0a2e-0006-4a10-8b00-000000000006',
    IBANS.TRY,
    IBANS.ELIF,
    '15000.00',
    '2026-11-22T10:10:00Z',
    'Tatil',
  ],
  [
    '5d1f0a2e-0007-4a10-8b00-000000000007',
    IBANS.SALARY,
    IBANS.TRY,
    '85000.00',
    '2026-12-01T09:15:00Z',
    'Maaş',
  ],
  [
    '5d1f0a2e-0008-4a10-8b00-000000000008',
    IBANS.TRY,
    IBANS.MARKET,
    '2119.35',
    '2026-12-03T19:20:00Z',
    'Market',
  ],
  [
    '5d1f0a2e-0009-4a10-8b00-000000000009',
    IBANS.ELIF,
    IBANS.TRY,
    '1200.00',
    '2026-12-05T08:45:00Z',
    'Borç iadesi',
  ],
  [
    '5d1f0a2e-0010-4a10-8b00-000000000010',
    IBANS.TRY,
    IBANS.ELIF,
    '640.00',
    '2026-12-06T21:00:00Z',
    'Hediye',
  ],
];

const USD_TX: readonly SeedTx[] = [
  [
    '5d1f0a2e-0101-4a10-8b00-000000000101',
    IBANS.SALARY,
    IBANS.USD,
    '3500.00',
    '2026-11-20T10:00:00Z',
    'Freelance',
  ],
  [
    '5d1f0a2e-0102-4a10-8b00-000000000102',
    IBANS.USD,
    IBANS.MARKET,
    '300.00',
    '2026-11-28T15:00:00Z',
    'Yazılım lisansı',
  ],
];

const withCurrency = (list: readonly SeedTx[], currency: 'TRY' | 'USD') =>
  list.map(([id, fromIban, toIban, amount, createdAt, description]) => ({
    id,
    fromIban,
    toIban,
    amount: { amount, currency },
    status: 'COMPLETED',
    createdAt,
    description,
  }));

export const seedTransactions = [...withCurrency(TRY_TX, 'TRY'), ...withCurrency(USD_TX, 'USD')];

export const seedUsers = [
  { id: OWNER_ID, username: 'aras', role: 'CUSTOMER', password: 'Demo1234!' },
  {
    id: '9e8d7c6b-5a49-4382-9716-05f4e3d2c1b0',
    username: 'admin',
    role: 'ADMIN',
    password: 'Demo1234!',
  },
] as const;
