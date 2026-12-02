import { z } from 'zod';

/** Spring Boot 3+ hata gövdesi: RFC 9457 ProblemDetail. Bilinmeyen alanlar korunur (loose). */
export const ProblemDetailSchema = z.looseObject({
  type: z.string().optional(),
  title: z.string().optional(),
  status: z.number().int().optional(),
  detail: z.string().optional(),
  instance: z.string().optional(),
  /** Bizim eklediğimiz iş hata kodu, örn. INSUFFICIENT_BALANCE */
  code: z.string().optional(),
  /** Alan bazlı doğrulama hataları: { amount: ['Pozitif olmalı'] } */
  errors: z.record(z.string(), z.array(z.string())).optional(),
});
export type ProblemDetail = z.infer<typeof ProblemDetailSchema>;

/** Ortak ata: `instanceof` kontrolü için. Tip olarak aşağıdaki AppError union'ını kullan. */
abstract class AppErrorBase extends Error {
  abstract readonly kind: string;
}

/** Sunucu yanıt verdi ama 2xx değil. */
export class ApiError extends AppErrorBase {
  override readonly name = 'ApiError';
  override readonly kind = 'api' as const;
  readonly status: number;
  readonly problem: ProblemDetail;

  constructor(status: number, problem: ProblemDetail) {
    super(problem.detail ?? problem.title ?? `HTTP ${String(status)}`);
    this.status = status;
    this.problem = problem;
  }

  get isClientError(): boolean {
    return this.status >= 400 && this.status < 500;
  }
}

/** Sunucuya hiç ulaşılamadı (ağ yok, CORS) ya da zaman aşımına uğradı. */
export class NetworkError extends AppErrorBase {
  override readonly name = 'NetworkError';
  override readonly kind = 'network' as const;
  readonly timedOut: boolean;

  constructor(cause: unknown, options: { timedOut?: boolean } = {}) {
    super(options.timedOut ? 'İstek zaman aşımına uğradı' : 'Sunucuya ulaşılamadı', { cause });
    this.timedOut = options.timedOut ?? false;
  }
}

/** Sunucu 2xx döndü ama gövde sözleşmeye (zod şemasına) uymuyor: backend ↔ önyüz DTO uyumsuzluğu. */
export class ContractError extends AppErrorBase {
  override readonly name = 'ContractError';
  override readonly kind = 'contract' as const;
  readonly issues: readonly z.core.$ZodIssue[];

  constructor(path: string, issues: readonly z.core.$ZodIssue[]) {
    super(`Beklenmeyen yanıt biçimi: ${path}`);
    this.issues = issues;
  }
}

/**
 * Discriminated union: `kind` alanına göre TS hangi sınıf olduğunu bilir (cast gerekmez).
 * TS karşılığı Java'daki sealed interface + pattern matching switch'tir.
 */
export type AppError = ApiError | NetworkError | ContractError;

export function isAppError(error: unknown): error is AppError {
  return error instanceof AppErrorBase;
}

/** Kullanıcıya gösterilecek mesaj. Exhaustive switch: yeni bir kind eklenirse derleme hatası verir. */
export function userMessage(error: AppError): string {
  switch (error.kind) {
    case 'api':
      // burada error'ın tipi otomatik olarak ApiError
      return error.problem.detail ?? error.problem.title ?? 'İşlem başarısız oldu.';
    case 'network':
      return error.timedOut
        ? 'Sunucu zamanında yanıt vermedi. Tekrar dene.'
        : 'Sunucuya ulaşılamadı. Bağlantını kontrol edip tekrar dene.';
    case 'contract':
      return 'Beklenmeyen bir yanıt alındı. Lütfen daha sonra tekrar dene.';
  }
}
