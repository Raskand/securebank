package com.securebank.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MainTest {

    private Account from;
    private Account to;

    @BeforeEach
    void setUp() {
        User owner = User.create("aras", "hash", Role.CUSTOMER);
        from = Account.open("TR330006100519786457841326", owner, Currency.getInstance("TRY"));
        to = Account.open("TR560001001234567890123456", owner, Currency.getInstance("TRY"));
        from.deposit(new BigDecimal("100"));
    }

    @Test
    void transferIkiHesabiDaGunceller() {
        Transaction tx = Main.transfer(from, to, new BigDecimal("30.10"));
        assertEquals(new BigDecimal("69.90"), from.getBalance());
        assertEquals(new BigDecimal("30.10"), to.getBalance());
        assertEquals(new BigDecimal("30.10"), tx.getAmount());
        assertEquals(from.getIban(), tx.getFromIban());
    }

    @Test
    void yetersizBakiyedeHicbirHesapDegismez() {
        assertThrows(IllegalStateException.class, () -> Main.transfer(from, to, new BigDecimal("100.01")));
        assertEquals(new BigDecimal("100.00"), from.getBalance());
        assertEquals(new BigDecimal("0.00"), to.getBalance());
    }

    @Test
    void farkliParaBirimiVeAyniHesapReddedilir() {
        Account usd = Account.open("TR120004600011888000012345", from.getOwner(), Currency.getInstance("USD"));
        assertThrows(IllegalArgumentException.class, () -> Main.transfer(from, usd, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> Main.transfer(from, from, BigDecimal.ONE));
    }
}
