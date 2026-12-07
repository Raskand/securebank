/// <reference types="node" />
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { AccountStatusSchema } from './account';
import { TransactionStatusSchema } from './transaction';
import { FailureReasonSchema } from './transfer';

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
  ])('%s', (file, frontend) => {
    expect([...frontend]).toEqual(javaEnumConstants(file));
  });
});
