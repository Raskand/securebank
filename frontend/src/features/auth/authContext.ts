import { createContext, use } from 'react';
import type { LoginRequest, Role, User } from '../../domain/auth';

/** Gün 15: oturum durumu sözleşmesi. Sağlayıcı: AuthProvider. */
export type AuthState =
  | { status: 'checking' }
  | { status: 'authenticated'; user: User }
  /** reason 'expired': oturum vardı ama refresh başarısız oldu (giriş ekranı bunu söyler) */
  | { status: 'anonymous'; reason?: 'expired' };

export type AuthContextValue = {
  state: AuthState;
  user: User | null;
  login: (request: LoginRequest) => Promise<User>;
  logout: () => Promise<void>;
  hasRole: (role: Role) => boolean;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const value = use(AuthContext);
  if (!value) throw new Error('useAuth, AuthProvider içinde kullanılmalı');
  return value;
}
