package com.securebank.core.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BankingExceptionTest {

    private static final String IBAN = "TR120006100519786457845678";

    @Test
    void hepsiBankingExceptionVeUnchecked() {
        List<BankingException> all = List.of(
                new InsufficientBalanceException(IBAN),
                new AccountNotFoundException(IBAN),
                new AccountFrozenException(IBAN),
                new AccountClosedException(IBAN),
                new DuplicateAccountException(IBAN));
        all.forEach(e -> assertTrue(e instanceof RuntimeException));
    }

    @Test
    void mesajlardaIbanMaskeliTr12YildizSon4() {
        List<BankingException> all = List.of(
                new InsufficientBalanceException(IBAN),
                new AccountNotFoundException(IBAN),
                new AccountFrozenException(IBAN),
                new AccountClosedException(IBAN),
                new DuplicateAccountException(IBAN));
        all.forEach(e -> {
            assertTrue(e.getMessage().contains("TR12****5678"), e.getMessage());
            assertFalse(e.getMessage().contains("0006100519786457"), e.getMessage());
        });
    }

    @Test
    void makineIcinSabitKod() {
        assertEquals("INSUFFICIENT_BALANCE", new InsufficientBalanceException(IBAN).code());
        assertEquals("ACCOUNT_NOT_FOUND", new AccountNotFoundException(IBAN).code());
        assertEquals("ACCOUNT_FROZEN", new AccountFrozenException(IBAN).code());
        // Önyüzle sözleşme (Gün 9 ProblemDetail.code): beşi de sabitlenir
        assertEquals("ACCOUNT_CLOSED", new AccountClosedException(IBAN).code());
        assertEquals("DUPLICATE_ACCOUNT", new DuplicateAccountException(IBAN).code());
    }
}
