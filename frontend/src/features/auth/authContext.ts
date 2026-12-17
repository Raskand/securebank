import { createContext, use } from 'react';
import type { LoginRequest, Role, User } from '../../domain/auth';

/** Gün 15: oturum durumu sözleşmesi. Sağlayıcı: AuthProvider. */
export type AuthState =
  | { status: 'checking' }
  | { status: 'authenticated'; user: User }
  /** reason 'expired': oturum vardı ama refresh başarısız oldu (giriş ekranı bunu söyler) */
  /** reason 'elsewhere': başka bir sekmede çıkış yapıldı ya da başka bir kullanıcı girdi (Gün 15 fix-2) */
  | { status: 'anonymous'; reason?: 'expired' | 'elsewhere' }
  /** Gün 15 fix: açılışta sunucuya ulaşılamadı (ağ, 5xx); oturum durumu bilinmiyor */
  | { status: 'unavailable' };

export type AuthContextValue = {
  state: AuthState;
  user: User | null;
  login: (request: LoginRequest) => Promise<User>;
  /** Başarısızsa fırlatır; oturum açık kalır */
  logout: () => Promise<void>;
  /** 'unavailable' durumunda açılış kontrolünü yeniden dene */
  retry: () => void;
  hasRole: (role: Role) => boolean;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const value = use(AuthContext);
  if (!value) throw new Error('useAuth, AuthProvider içinde kullanılmalı');
  return value;
}
