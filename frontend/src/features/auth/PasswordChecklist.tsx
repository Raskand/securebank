import { Check, X } from 'lucide-react';
import { PASSWORD_RULES } from '../../domain/passwordPolicy';

/**
 * Gün 13: canlı şifre politikası kontrol listesi (backend `PasswordPolicy` ile aynı kurallar). Her madde ikonla VE
 * metinle durumunu söyler (renk tek başına bilgi taşımaz; ekran okuyucu "karşılandı / karşılanmadı" duyar).
 * `aria-live` yok: her tuşta yedi maddeyi yeniden okumak gürültü olur; kullanıcı listeye kendisi gider.
 */
export function PasswordChecklist({ password, username }: { password: string; username: string }) {
  return (
    <ul aria-label="Şifre kuralları" className="space-y-1 text-sm">
      {PASSWORD_RULES.map((rule) => {
        const ok = rule.test(password, username);
        return (
          <li
            key={rule.id}
            className={`flex items-center gap-2 ${ok ? 'text-emerald-700' : 'text-fg-muted'}`}
          >
            {ok ? <Check size={16} aria-hidden /> : <X size={16} aria-hidden />}
            <span>
              {rule.message}
              <span className="sr-only">{ok ? ': karşılandı' : ': karşılanmadı'}</span>
            </span>
          </li>
        );
      })}
    </ul>
  );
}
