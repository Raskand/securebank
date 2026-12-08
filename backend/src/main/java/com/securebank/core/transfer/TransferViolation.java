package com.securebank.core.transfer;

import java.util.Objects;

/** Bir transfer kuralının ihlali: makine için sebep + insan için mesaj. */
public record TransferViolation(FailureReason reason, String message) {

    public TransferViolation {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(message, "message");
    }
}
