package com.securebank.core.statement;

import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Hesap ekstresi: tarih aralığındaki işlemler (en yeniden eskiye), gelen/giden toplamları ve en yüksek 5 işlem.
 * Listeler değiştirilemez (compact constructor'da {@code List.copyOf}).
 *
 * <p><b>Alanlar farklı kümelerden gelir:</b> {@code transactions} aralıktaki TÜM işlemlerdir (PENDING/FAILED dahil,
 * durumlarıyla gösterilir); {@code totalIncoming}, {@code totalOutgoing} ve {@code topTransactions} ise SADECE
 * COMPLETED işlemlerden hesaplanır. Gün 9'da DTO'ya / OpenAPI'ye çevirirken bu kural korunmalı ve belgelenmeli.
 */
public record Statement(
        String iban,
        LocalDate from,
        LocalDate to,
        List<Transaction> transactions,
        Money totalIncoming,
        Money totalOutgoing,
        List<Transaction> topTransactions) {

    public Statement {
        Objects.requireNonNull(iban, "iban");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        transactions = List.copyOf(transactions);
        Objects.requireNonNull(totalIncoming, "totalIncoming");
        Objects.requireNonNull(totalOutgoing, "totalOutgoing");
        topTransactions = List.copyOf(topTransactions);
    }
}
