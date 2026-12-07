package com.securebank.core;

import com.securebank.core.model.Account;
import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

/**
 * Gün 1: iki hesap arasında basit transfer.
 *
 * <p>Çalıştırma: {@code mvn -q package && java -jar target/bank-core-0.1.0-SNAPSHOT.jar}
 */
public final class Main {

    private static final Currency TRY = Currency.getInstance("TRY");

    private Main() {}

    public static void main(String[] args) {
        User aras = User.create("aras", "$2a$10$demoHashDemoHashDemoHa", Role.CUSTOMER);
        User elif = User.create("elif", "$2a$10$demoHashDemoHashDemoHb", Role.CUSTOMER);

        Account from = Account.open("TR33 0006 1005 1978 6457 8413 26", aras, TRY);
        Account to = Account.open("TR56 0001 0012 3456 7890 1234 56", elif, TRY);
        from.deposit(new BigDecimal("1000.00"));

        System.out.println("Önce  : " + from + " | " + to);
        Transaction tx = transfer(from, to, new BigDecimal("250.75"));
        System.out.println("İşlem : " + tx);
        System.out.println("Sonra : " + from + " | " + to);

        try {
            transfer(from, to, new BigDecimal("5000"));
        } catch (IllegalStateException e) {
            System.out.println("Reddedildi: " + e.getMessage() + " | bakiyeler değişmedi: "
                    + from.getBalance() + " / " + to.getBalance());
        }

        // BigDecimal neden String ile oluşturulur?
        System.out.println("new BigDecimal(0.1)   = " + new BigDecimal(0.1));
        System.out.println("new BigDecimal(\"0.1\") = " + new BigDecimal("0.1"));
    }

    /**
     * Basit transfer. Önce TÜM kurallar kontrol edilir, sonra iki hesap değiştirilir. Böylece
     * "gönderenden düştü ama alıcıya geçmedi" ara durumu oluşmaz. (Çok kullanıcılı ortamda bu da
     * yetmez: Gün 5'te kilitler, Gün 10'da @Transactional ve veritabanı kilidi gelecek.)
     */
    static Transaction transfer(Account from, Account to, BigDecimal amount) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from.getIban().equals(to.getIban())) {
            throw new IllegalArgumentException("Aynı hesaba transfer yapılamaz");
        }
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new IllegalArgumentException("Para birimleri farklı: " + from.getCurrency() + " → " + to.getCurrency());
        }
        if (!from.canWithdraw(amount)) {
            throw new IllegalStateException("Yetersiz bakiye: " + IbanMask.mask(from.getIban()));
        }
        from.withdraw(amount);
        to.deposit(amount);
        return Transaction.of(from.getIban(), to.getIban(), amount);
    }
}
