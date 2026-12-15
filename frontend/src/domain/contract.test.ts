/// <reference types="node" />
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { ProblemDetailSchema } from '../services/http/errors';
import { PASSWORD_RULES } from './passwordPolicy';
import {
  AccountLimitsSchema,
  AccountSchema,
  AccountStatusSchema,
  AccountSummaryListSchema,
  MonthlySummarySchema,
} from './account';
import { FxBoardSchema, StockBoardSchema } from './market';
import { CurrencySchema } from './money';
import { StatementSchema } from './statement';
import { TransactionPageSchema, TransactionStatusSchema } from './transaction';
import { FailureReasonSchema, TransferSchema } from './transfer';

/**
 * Sözleşme testi: önyüzdeki enum'lar backend'deki Java enum'larıyla BİREBİR mi?
 * Java dosyası okunup sabitler ayrıştırılır. Backend'e yeni bir durum eklenip önyüz güncellenmezse bu test kırılır.
 */
const JAVA_ROOT = '../../../backend/src/main/java/com/securebank/core/';

/**
 * Sınır: basit enum'lar için (sabitler virgülle ayrılmış, ilk `;` ya da `}`'ye kadar). Sabite constructor argümanı
 * (`ACTIVE("Aktif")`) ya da sabitler arasında `{@link …}` içeren yorum eklenirse ayrıştırma bozulur ve test KIRILIR
 * (fail-closed). O gün burayı gerçek bir ayrıştırıcıyla değiştir.
 */
function javaEnumConstants(relativePath: string): string[] {
  const source = readFileSync(
    fileURLToPath(new URL(JAVA_ROOT + relativePath, import.meta.url)),
    'utf8',
  );
  const body = /enum\s+\w+\s*\{([^;}]*)/.exec(source)?.[1] ?? '';
  return body
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/.*$/gm, '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

describe('backend ↔ önyüz enum sözleşmesi', () => {
  it.each([
    ['model/AccountStatus.java', AccountStatusSchema.options],
    ['model/TransactionStatus.java', TransactionStatusSchema.options],
    ['transfer/FailureReason.java', FailureReasonSchema.options],
    // Gün 9: API'nin kabul ettiği para birimleri
    ['../api/common/CurrencyCode.java', CurrencySchema.options],
  ])('%s', (file, frontend) => {
    expect([...frontend]).toEqual(javaEnumConstants(file));
  });
});

/**
 * Gün 9: ortak JSON örnekleri (contract/examples). Backend'deki ContractExamplesTest gerçek API yanıtının bu
 * örneklerle aynı şekilde olduğunu doğrular; burada örneklerin önyüz şemalarından geçtiği doğrulanır.
 * İki test birlikte: backend ↔ önyüz DTO uyumu, iki taraf da ayrı ayrı çalışırken.
 */
const EXAMPLES_ROOT = '../../../contract/examples/';

function example(name: string): unknown {
  // Şablon dizesi değil birleştirme: Vite `new URL(`…`, import.meta.url)` kalıbını varlık (asset) yoluna çeviriyor
  return JSON.parse(
    readFileSync(fileURLToPath(new URL(EXAMPLES_ROOT + name, import.meta.url)), 'utf8'),
  );
}

describe('contract/examples ↔ zod şemaları', () => {
  it.each([
    ['account.json', AccountSchema],
    ['account-summary.json', AccountSummaryListSchema],
    ['transfer.json', TransferSchema],
    ['statement.json', StatementSchema],
    ['transactions-page.json', TransactionPageSchema],
    ['limits.json', AccountLimitsSchema],
    ['monthly-summary.json', MonthlySummarySchema],
    ['problem-daily-limit.json', ProblemDetailSchema],
    ['problem-insufficient-balance.json', ProblemDetailSchema],
    ['problem-validation.json', ProblemDetailSchema],
    // ui-refactors-2
    ['markets-fx.json', FxBoardSchema],
    ['markets-stocks.json', StockBoardSchema],
  ] as const)('%s', (file, schema) => {
    expect(schema.safeParse(example(file)).error).toBeUndefined();
  });

  it('iş hatası örneğinin kodu FailureReason değeri', () => {
    const problem = ProblemDetailSchema.parse(example('problem-insufficient-balance.json'));
    expect(FailureReasonSchema.safeParse(problem.code).success).toBe(true);
  });
});

describe('şifre politikası sözleşmesi (Gün 13)', () => {
  it('kural kimlikleri ve sırası backend PasswordPolicy ile aynı', () => {
    const source = readFileSync(
      fileURLToPath(new URL(JAVA_ROOT + '../security/PasswordPolicy.java', import.meta.url)),
      'utf8',
    );
    const javaIds = [...source.matchAll(/new Rule\("([A-Z_]+)"/g)].map((m) => m[1]);
    expect(PASSWORD_RULES.map((r) => r.id)).toEqual(javaIds);
  });

  it('ortak örnek tablosu (contract/examples/password-policy.json) backend ile aynı ihlalleri verir', () => {
    const { cases } = example('password-policy.json') as {
      cases: { username: string; password: string; violations: string[] }[];
    };
    for (const c of cases) {
      const ids = PASSWORD_RULES.filter((r) => !r.test(c.password, c.username)).map((r) => r.id);
      expect(ids, `${c.username} / ${c.password}`).toEqual(c.violations);
    }
  });
});
