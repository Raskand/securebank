import { z } from 'zod';

export const RoleSchema = z.enum(['CUSTOMER', 'ADMIN']);
export type Role = z.infer<typeof RoleSchema>;

export const UserSchema = z.object({
  id: z.uuid(),
  username: z.string(),
  role: RoleSchema,
});
export type User = z.infer<typeof UserSchema>;

/**
 * Giriş: sadece boş olmasın. Şifre politikası GİRİŞTE uygulanmaz (politika değişse bile eski şifreyle girilebilmeli);
 * kurallar kayıtta (`RegisterRequestSchema`).
 */
export const LoginRequestSchema = z.object({
  username: z.string().trim().min(1, 'Kullanıcı adını gir'),
  password: z.string().min(1, 'Şifreni gir'),
});
export type LoginRequest = z.infer<typeof LoginRequestSchema>;

/** Access token yanıtta döner; refresh token HttpOnly cookie'de kalır (JS göremez). */
export const LoginResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int().positive(),
  user: UserSchema,
});
export type LoginResponse = z.infer<typeof LoginResponseSchema>;

/**
 * /auth/refresh yanıtı: yeni access token (refresh cookie'si sunucu tarafından döndürülür/rotasyona girer). Gün 15:
 * backend login ile aynı gövdeyi döner (user dahil); burada zorunlu değil, eski yanıtlarla da uyumlu.
 */
export const RefreshResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int().positive(),
  user: UserSchema.optional(),
});
export type RefreshResponse = z.infer<typeof RefreshResponseSchema>;

/** Gün 13: kayıt. Kullanıcı adı backend'deki `@Pattern` ile aynı; şifre kuralları `passwordPolicy.ts`. */
export const USERNAME_PATTERN = /^[A-Za-z0-9._-]{3,50}$/;

export const RegisterRequestSchema = z.object({
  username: z
    .string()
    .trim()
    .regex(USERNAME_PATTERN, '3–50 karakter; harf, rakam, nokta, tire, alt çizgi'),
  password: z.string(),
});
export type RegisterRequest = z.infer<typeof RegisterRequestSchema>;
