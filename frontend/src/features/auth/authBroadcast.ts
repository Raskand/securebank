/**
 * Gün 15 fix-2: sekmeler arası oturum duyurusu (BroadcastChannel). Refresh cookie'si tarayıcının tüm sekmelerinde ortak,
 * ama her sekmenin access token'ı ve önbelleği kendi belleğinde. Bir sekmede çıkış ya da başka bir kullanıcıyla giriş
 * olunca diğerleri bunu duyar, token'ı ve önbelleği temizleyip girişe döner.
 *
 * Bu sadece iyi niyetli istemciyi kapsar (ör. kapalı ya da uyuyan sekme duymaz). Kesin koruma backend'de: çıkış oturum
 * kimliğini (sid) iptal eder, diğer sekmelerin token'ları sunucuda da geçersizdir.
 */
export type AuthBroadcast = { type: 'logout' } | { type: 'login'; userId: string };

const CHANNEL = 'securebank-auth';

export function openAuthChannel(onMessage: (message: AuthBroadcast) => void): {
  post: (message: AuthBroadcast) => void;
  close: () => void;
} {
  if (typeof BroadcastChannel === 'undefined') {
    return { post: () => undefined, close: () => undefined };
  }
  const channel = new BroadcastChannel(CHANNEL);
  channel.onmessage = (event: MessageEvent<AuthBroadcast>) => {
    onMessage(event.data);
  };
  return {
    post: (message) => {
      channel.postMessage(message);
    },
    close: () => {
      channel.close();
    },
  };
}
