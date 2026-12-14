package com.securebank.config;

import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.service.AccountTransferService;
import com.securebank.core.service.AuditService;
import com.securebank.core.service.TransferService;
import com.securebank.core.statement.StatementService;
import com.securebank.core.transfer.TransferValidator;
import com.securebank.persistence.AuditLogWriter;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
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
 * <p><b>Eşzamanlılık:</b> bean'ler singleton, istekler paralel thread'lerde. {@link AccountTransferService} tek başına
 * kilit almaz; HTTP'den gelen transferler {@code TransferExecutor} üzerinden tek {@code @Transactional} içinde, iki
 * hesap satırı ID sırasıyla {@code SELECT ... FOR UPDATE} ile kilitlenerek yürür (Gün 11). Gün 5'in bellek içi
 * {@code AccountLocks}'u (tek JVM'de geçerli) HTTP yolundan çıktı; deney ve testlerinde duruyor.
 *
 * <p>Gün 10: {@code InMemory*Repository} bean'leri JPA adaptörleriyle değişti; servislere dokunulmadı (arayüze
 * bağımlılar). Bellek içi depolar çekirdeğin birim testlerinde kalıyor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TransferLimitsProperties.class)
public class CoreConfig {

    /** Bankacılık günü Türkiye saatine göre (ekstre gün sınırları). */
    public static final ZoneId BANK_ZONE = ZoneId.of("Europe/Istanbul");

    /** Testte sabit saat verilebilsin diye Clock da bean. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    // Gün 10: AccountRepository, TransactionRepository ve UserRepository artık persistence paketindeki JPA
    // adaptörleri (@Repository). Servisler arayüze bağımlı olduğu için aşağıdaki bean metotları değişmedi.

    /** Denetim kayıtları DB'ye (audit_logs); bellekte birikmez. */
    @Bean
    AuditService auditService(Clock clock, AuditLogWriter auditLogWriter) {
        return new AuditService(clock, auditLogWriter);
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
    AccountTransferService accountTransferService(AccountRepository accounts, TransactionRepository transactions,
            AuditService audit, TransferValidator validator) {
        return new AccountTransferService(accounts, transactions, audit, validator);
    }

    @Bean
    StatementService statementService(AccountRepository accounts, TransactionRepository transactions) {
        return new StatementService(accounts, transactions, BANK_ZONE);
    }
}
