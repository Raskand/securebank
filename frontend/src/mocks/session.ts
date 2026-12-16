import type { User } from '../domain/auth';

/**
 * Gün 15: sahte oturum (MSW ve InMemoryAuthService ortak). Gerçek backend'de oturum, tarayıcının sakladığı HttpOnly
 * refresh cookie'sidir: sayfa yenilense de kalır. Burada onu `sessionStorage` taklit eder (SADECE sahte modda; gerçek
 * modda hiçbir token tarayıcı deposuna yazılmaz). Böylece sahte modda da sayfa yenilenince AuthProvider
 * /auth/refresh ile oturumu geri yükler, yeniden giriş istemez.
 */
const KEY = 'securebank:mock-refresh-session';

export const mockSession = {
  get(): User | null {
    try {
      const raw = sessionStorage.getItem(KEY);
      return raw ? (JSON.parse(raw) as User) : null;
    } catch {
      return null;
    }
  },
  set(user: User | null): void {
    try {
      if (user) sessionStorage.setItem(KEY, JSON.stringify(user));
      else sessionStorage.removeItem(KEY);
    } catch {
      // depo erişilemez (gizli mod vb.): oturum sadece bu sayfa ömrü kadar
    }
  },
};
