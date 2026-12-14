package com.securebank.app;

import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * GEÇİCİ (Gün 9–12): kimlik doğrulama Gün 13'te geliyor; o güne kadar tüm istekler bu müşteri adına.
 * Sabit UUID: uygulama yeniden başlasa da aynı kullanıcı (Gün 10'da DB'deki seed kullanıcıyla eşleşecek).
 */
@Component
class DemoCurrentUserProvider implements CurrentUserProvider {

    static final UUID DEMO_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final User demo = new User(DEMO_USER_ID, "aras", "{noop}gun13te-bcrypt", Role.CUSTOMER);

    @Override
    public User currentUser() {
        return demo;
    }
}
