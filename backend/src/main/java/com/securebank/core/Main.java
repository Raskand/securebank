package com.securebank.core;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.service.TransferService;
import com.securebank.core.transfer.TransferResult;
import java.math.BigDecimal;
import java.util.Currency;

/**
 * Gün 1–2 örneği: iki hesap arasında transfer, sonuç sealed {@link TransferResult} ile.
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
        from.deposit(Money.of("1000.00", TRY));

        TransferService service = new TransferService();
        System.out.println("Önce  : " + from + " | " + to);
        print(service.transfer(from, to, Money.of("250.75", TRY)));
        print(service.transfer(from, to, Money.of("5000", TRY)));
        to.freeze();
        print(service.transfer(from, to, Money.of("10", TRY)));
        System.out.println("Sonra : " + from + " | " + to);

        // BigDecimal neden String ile oluşturulur?
        System.out.println("new BigDecimal(0.1)   = " + new BigDecimal(0.1));
        System.out.println("new BigDecimal(\"0.1\") = " + new BigDecimal("0.1"));
    }

    private static void print(TransferResult result) {
        System.out.println(TransferService.describe(result));
    }
}
