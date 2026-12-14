package com.securebank.app;

import com.securebank.core.model.User;

/**
 * "İşlemi kim yapıyor?" sorusunun tek cevabı. Gün 9–12: sabit demo kullanıcı ({@link DemoCurrentUserProvider});
 * Gün 13: Spring Security'nin {@code SecurityContext}'inden gelen kullanıcı. Servisler bu arayüze bağımlı olduğu için
 * o gün sadece gerçekleştirme değişir.
 */
public interface CurrentUserProvider {

    User currentUser();
}
