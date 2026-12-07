package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void toStringSifreHashiniIcermez() {
        User user = User.create("aras", "$2a$10$gizliHash", Role.CUSTOMER);
        assertFalse(user.toString().contains("gizliHash"));
    }

    @Test
    void bosKullaniciAdiReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> User.create(" ", "hash", Role.CUSTOMER));
    }
}
