/**
 * Backend API sözleşmesinin TEK giriş noktası (Gün 2 kriteri: `src/api/types.ts`).
 *
 * Tipler elle yazılmıyor; `src/domain/` altındaki zod şemalarından türetiliyor. Böylece aynı tanım hem
 * derleme zamanında tip, hem çalışma zamanında doğrulama yapıyor (backend yanlış JSON dönerse ContractError).
 *
 * | Önyüz tipi        | Backend karşılığı                                    |
 * |-------------------|------------------------------------------------------|
 * | Money             | record Money(BigDecimal amount, Currency currency)   |
 * | Account           | Account (AccountResponse DTO, Gün 9)                 |
 * | AccountStatus     | enum AccountStatus                                   |
 * | Transaction       | record Transaction                                   |
 * | TransactionStatus | enum TransactionStatus                               |
 * | TransferRequest   | TransferRequest DTO (Gün 9)                          |
 * | TransferResult    | sealed TransferResult: API tipi DEĞİL; HTTP'de ProblemDetail, önyüzde adaptör (transferResult.ts) |
 * | FailureReason     | enum FailureReason                                   |
 * | ProblemDetail     | org.springframework.http.ProblemDetail (RFC 9457)    |
 */
export type { Money, Currency, DecimalString } from '../domain/money';
export type { Account, AccountStatus } from '../domain/account';
export type { Iban } from '../domain/iban';
export type { Transaction, TransactionStatus } from '../domain/transaction';
export type {
  CreateTransferRequest as TransferRequest,
  Transfer,
  TransferStatus,
  TransferResult,
  FailureReason,
} from '../domain/transfer';
export type { ProblemDetail } from '../services/http/errors';
export type { User, Role } from '../domain/auth';
