package com.securebank.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Gün 13 fix: şifre politikası sözleşmesi. Aynı örnek tabloyu önyüz de çalıştırıyor ({@code contract.test.ts}).
 * İlk sürümde sadece kural KİMLİKLERİ karşılaştırılıyordu; kuralların davranışı (Türkçe büyük/küçük harf, bayt sayımı)
 * ayrışınca yakalanmadı. Spring'siz birim testi.
 */
class PasswordPolicyContractTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void ornekTablosuOnyuzleAyniSonucuVerir() throws Exception {
        String json = Files.readString(Path.of("..", "contract", "examples", "password-policy.json"));
        List<Map<String, Object>> cases = JsonPath.read(json, "$.cases");

        assertThat(cases).isNotEmpty();
        for (Map<String, Object> c : cases) {
            String username = (String) c.get("username");
            String password = (String) c.get("password");
            @SuppressWarnings("unchecked")
            List<String> expected = (List<String>) c.get("violations");
            assertThat(policy.violatedRuleIds(username, password)).as("%s / %s", username, password)
                    .isEqualTo(expected);
        }
    }
}
