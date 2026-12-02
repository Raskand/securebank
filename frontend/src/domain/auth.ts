import { z } from 'zod';

export const RoleSchema = z.enum(['CUSTOMER', 'ADMIN']);
export type Role = z.infer<typeof RoleSchema>;

export const UserSchema = z.object({
  id: z.uuid(),
  username: z.string(),
  role: RoleSchema,
});
export type User = z.infer<typeof UserSchema>;

export const LoginRequestSchema = z.object({
  username: z.string().min(3, 'Kullanıcı adı en az 3 karakter'),
  password: z.string().min(8, 'Şifre en az 8 karakter'),
});
export type LoginRequest = z.infer<typeof LoginRequestSchema>;

/** Access token yanıtta döner; refresh token HttpOnly cookie'de kalır (JS göremez). */
export const LoginResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int().positive(),
  user: UserSchema,
});
export type LoginResponse = z.infer<typeof LoginResponseSchema>;

/** /auth/refresh yanıtı: yeni access token (refresh cookie'si sunucu tarafından döndürülür/rotasyona girer). */
export const RefreshResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int().positive(),
});
export type RefreshResponse = z.infer<typeof RefreshResponseSchema>;
