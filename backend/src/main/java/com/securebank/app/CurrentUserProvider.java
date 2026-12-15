package com.securebank.app;

import com.securebank.core.model.User;

/**
 * "İşlemi kim yapıyor?" sorusunun tek cevabı. Gün 9–12: sabit demo kullanıcı ({@code DemoCurrentUserProvider},
 * kaldırıldı). Gün 13+: Spring Security'nin {@code SecurityContext}'i ({@code SecurityCurrentUserProvider}). Servisler
 * bu arayüze bağımlı olduğu için o gün sadece gerçekleştirme değişti.
 */
public interface CurrentUserProvider {

    User currentUser();
}
