package com.securebank.config;

import com.securebank.core.concurrency.AccountLocks;
import com.securebank.core.concurrency.ConcurrentTransferService;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.InMemoryAccountRepository;
import com.securebank.core.repository.InMemoryTransactionRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.service.AccountTransferService;
import com.securebank.core.service.AuditService;
import com.securebank.core.service.TransferService;
import com.securebank.core.statement.StatementService;
import com.securebank.core.transfer.TransferValidator;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Gün 8: 1. haftanın alan sınıfları Spring bean'i oluyor.
 *
 * <p><b>Neden {@code @Service} değil de {@code @Bean}?</b> {@code com.securebank.core} paketi 1. haftadan beri
 * framework'süz; tek bir Spring import'u yok ve testleri Spring olmadan saniyeler içinde koşuyor. Bean'leri burada
 * tanımlamak bu ayrımı korur (hexagonal mimarideki "çekirdek framework'ü bilmez" fikri). Bir diğer sebep:
 * {@link AccountTransferService} ve {@link AuditService}'in birden çok constructor'ı var; {@code @Service} olsalardı
 * Spring hangisini seçeceğini bilemez, {@code @Autowired} işareti gerekirdi. {@code @Bean} metodunda seçimi biz yapıyoruz.
 *
 * <p><b>Constructor injection:</b> bağımlılıklar metot parametresi olarak gelir, Spring çözer. Field injection
 * ({@code @Autowired private X x}) yok: bağımlılık final olamaz, test için reflection gerekir, döngüsel bağımlılık
 * gizlenir.
 *
 * <p><b>Eşzamanlılık (Gün 9, Gün 8 denetimi):</b> bean'ler singleton, istekler paralel thread'lerde. Bellek içi
 * depolar okuma/yazma kilidiyle thread-safe; {@link AccountTransferService} ise tek başına DEĞİL (iki istek aynı
 * hesabın bakiyesini aynı anda değiştirebilir). Bu yüzden HTTP'den gelen transferler her zaman
 * {@code TransferApplicationService} üzerinden, iki hesabın {@link AccountLocks} kilidi alınarak yürür; Gün 11'de
 * yerini DB'de {@code PESSIMISTIC_WRITE} alacak.
 *
 * <p>Gün 10'da {@code InMemory*Repository} bean'leri JPA'lı gerçekleştirmelerle değişecek; servisler arayüze
 * bağımlı olduğu için onlara dokunulmayacak.
 */
@Configuration(proxyBeanMethods = false)
public class CoreConfig {

    /** Bankacılık günü Türkiye saatine göre (ekstre gün sınırları). */
    static final ZoneId BANK_ZONE = ZoneId.of("Europe/Istanbul");

    /** Testte sabit saat verilebilsin diye Clock da bean. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AccountRepository accountRepository() {
        return new InMemoryAccountRepository();
    }

    @Bean
    TransactionRepository transactionRepository() {
        return new InMemoryTransactionRepository();
    }

    @Bean
    AuditService auditService(Clock clock) {
        return new AuditService(clock);
    }

    @Bean
    TransferValidator transferValidator() {
        return new TransferValidator();
    }

    @Bean
    TransferService transferService(TransferValidator validator) {
        return new TransferService(validator);
    }

    @Bean
    AccountLocks accountLocks() {
        return new AccountLocks();
    }

    @Bean
    ConcurrentTransferService concurrentTransferService(TransferService transferService, AccountLocks locks) {
        return new ConcurrentTransferService(transferService, locks);
    }

    @Bean
    AccountTransferService accountTransferService(AccountRepository accounts, TransactionRepository transactions,
            AuditService audit, TransferValidator validator) {
        return new AccountTransferService(accounts, transactions, audit, validator);
    }

    @Bean
    StatementService statementService(AccountRepository accounts, TransactionRepository transactions) {
        return new StatementService(accounts, transactions, BANK_ZONE);
    }
}
