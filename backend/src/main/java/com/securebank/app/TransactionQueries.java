package com.securebank.app;

import com.securebank.core.model.Transaction;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Gün 11: sayfalı okuma portu. Çekirdeğin {@code TransactionRepository}'si sayfalama bilmiyor (Spring'siz); sayfalama
 * bir sorgu (okuma) ihtiyacı, uygulama katmanında Spring Data'nın {@link Pageable}/{@link Page} tipleriyle.
 */
public interface TransactionQueries {

    /** [from, to) aralığı; hesap yoksa boş sayfa. */
    Page<Transaction> pageByIban(String iban, Instant from, Instant to, Pageable pageable);
}
