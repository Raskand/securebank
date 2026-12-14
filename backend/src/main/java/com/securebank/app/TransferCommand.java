package com.securebank.app;

import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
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
        return String.join("|",
                Account.canonicalIban(fromIban),
                Account.canonicalIban(toIban),
                amount.amount().stripTrailingZeros().toPlainString(),
                amount.currency().getCurrencyCode(),
                description == null ? "" : description);
    }
}
