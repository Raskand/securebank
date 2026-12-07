package com.securebank.core.exception;

/**
 * Tüm alan (domain) hatalarının tabanı.
 *
 * <p><b>Neden {@code RuntimeException} (unchecked)?</b> Checked exception her çağıran katmanı {@code throws} yazmaya
 * zorlar; çoğu katman bu hatayla bir şey yapamaz, sadece yukarı iletir. Spring'de {@code @Transactional} de varsayılan
 * olarak sadece unchecked exception'da rollback yapar; Gün 9'da {@code @RestControllerAdvice} bunları tek yerde
 * ProblemDetail'e çevirecek.
 *
 * <p>{@link #code()}: makinenin okuyacağı sabit kod (önyüzde {@code ProblemDetail.code}); mesaj insan için.
 * Mesajlarda IBAN HER ZAMAN maskeli ({@code TR12****5678}).
 */
public abstract class BankingException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    protected BankingException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
