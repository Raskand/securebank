package com.securebank.app;

import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** Transfer isteğinin uygulama katmanındaki hâli (HTTP'den bağımsız). */
public record TransferCommand(String fromIban, String toIban, Money amount, String description) {

    public TransferCommand {
        Objects.requireNonNull(fromIban, "fromIban");
        Objects.requireNonNull(toIban, "toIban");
        Objects.requireNonNull(amount, "amount");
    }

    /**
     * Idempotency parmak izi: isteğin TÜM alanları, kanonik biçimde. "10" ile "10.00" aynı tutar
     * ({@code stripTrailingZeros}), "tr33 0006…" ile "TR330006…" aynı IBAN. Aynı anahtar farklı parmak iziyle gelirse 422.
     */
    String fingerprint() {
        String canonical = String.join("|",
                Account.canonicalIban(fromIban),
                Account.canonicalIban(toIban),
                amount.amount().stripTrailingZeros().toPlainString(),
                amount.currency().getCurrencyCode(),
                description == null ? "" : description);
        // Gün 10: DB'de saklandığı için özet (SHA-256, 64 hex): sabit uzunluk, IBAN düz metin olarak ikinci bir
        // sütunda daha durmaz
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 her JDK'da zorunlu", e);
        }
    }
}
