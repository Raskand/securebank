package com.securebank.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import org.springframework.stereotype.Component;

/**
 * Gün 13: şifre politikası. Önyüzdeki canlı kontrol listesi ({@code frontend/src/domain/passwordPolicy.ts}) AYNI
 * kuralları aynı sırayla gösterir; asıl kontrol burada (istemci atlatılabilir).
 *
 * <p>Uzunluk en etkili kural (NIST SP 800-63B): 10 karakter alt sınır. Karakter sınıfı kuralları bankacılık
 * mevzuatı/iç politika gereği.
 *
 * <p><b>72 bayt (Gün 13 denetimi):</b> BCrypt girdinin sadece ilk 72 BAYTINI kullanır; güncel Spring Security daha
 * uzununda istisna atar (önceki sürümler sonunu sessizce yok sayardı). Karakter sınırı (64) bunu garanti ETMEZ: Türkçe
 * harfler UTF-8'de 2 bayt, 40 tane "ş" 80 bayttır. Bu yüzden ayrı bir bayt kuralı var. Önyüz: {@code TextEncoder}.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 64;
    public static final int MAX_BYTES = 72;

    public record Rule(String id, String message, BiPredicate<String, String> satisfied) {}

    private static final List<Rule> RULES = List.of(
            new Rule("MIN_LENGTH", "En az " + MIN_LENGTH + " karakter", (u, p) -> p.length() >= MIN_LENGTH),
            new Rule("MAX_LENGTH", "En fazla " + MAX_LENGTH + " karakter", (u, p) -> p.length() <= MAX_LENGTH),
            new Rule("MAX_BYTES", "En fazla " + MAX_BYTES + " bayt (Türkçe harfler 2 bayt sayılır)",
                    (u, p) -> p.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES),
            new Rule("LOWERCASE", "En az bir küçük harf", (u, p) -> p.chars().anyMatch(Character::isLowerCase)),
            new Rule("UPPERCASE", "En az bir büyük harf", (u, p) -> p.chars().anyMatch(Character::isUpperCase)),
            new Rule("DIGIT", "En az bir rakam", (u, p) -> p.chars().anyMatch(Character::isDigit)),
            new Rule("SYMBOL", "En az bir özel karakter (! . - _ @ # gibi)",
                    (u, p) -> p.chars().anyMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c))),
            new Rule("NOT_USERNAME", "Kullanıcı adını içermemeli",
                    (u, p) -> u.isBlank() || !p.toLowerCase(Locale.ROOT).contains(u.toLowerCase(Locale.ROOT))));

    public List<Rule> rules() {
        return RULES;
    }

    /** Sağlanmayan kuralların kimlikleri (sözleşme testi: önyüzle aynı tablo). */
    public List<String> violatedRuleIds(String username, String password) {
        return RULES.stream()
                .filter(rule -> !rule.satisfied().test(username == null ? "" : username, password))
                .map(Rule::id)
                .toList();
    }

    /** Sağlanmayan kuralların mesajları (boşsa şifre geçerli). */
    public List<String> violations(String username, String password) {
        List<String> violations = new ArrayList<>();
        for (Rule rule : RULES) {
            if (!rule.satisfied().test(username == null ? "" : username, password)) {
                violations.add(rule.message());
            }
        }
        return violations;
    }
}
