package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.IbanMask;
import com.securebank.core.repository.AccountRepository;
import com.securebank.persistence.AuthAuditLog;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 15: yönetici işlemleri. Hesap dondurma/çözme: sahiplik kontrolü YOK (yönetici her hesaba erişir); yetki kontrolü
 * {@code AdminController}'daki {@code @PreAuthorize}'da ve URL kuralında. Her işlem audit'e yazılır (kim, hangi hesap).
 *
 * <p>Satır kilidiyle: aynı anda yürüyen bir transfer bakiye yazarken dondurma kaybolmasın (Gün 11'deki
 * {@code lockForUpdate}; dondurma da hesabın satırını değiştiren bir yazma).
 */
@Service
public class AdminAccountService {

    private final AccountRepository accounts;
    private final CurrentUserProvider currentUser;
    private final AuthAuditLog audit;

    public AdminAccountService(AccountRepository accounts, CurrentUserProvider currentUser, AuthAuditLog audit) {
        this.accounts = accounts;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    /** Gün 18: arama terimi en az bu kadar karakter (tek harfle tüm müşterileri listelemek yok). */
    public static final int MIN_QUERY = 3;
    public static final int MAX_RESULTS = 20;

    /**
     * Gün 18: IBAN ya da kullanıcı adı parçasıyla arama. IBAN boşluklu yazılabilir (önyüz gruplu gösteriyor).
     * Terim çok kısaysa boş sonuç; en fazla {@value #MAX_RESULTS} hesap.
     */
    @Transactional(readOnly = true)
    public List<Account> search(String query) {
        String trimmed = query == null ? "" : query.strip();
        if (trimmed.length() < MIN_QUERY) {
            return List.of();
        }
        String ibanPart = trimmed.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        List<Account> found = accounts.search(ibanPart, trimmed.toLowerCase(Locale.ROOT), MAX_RESULTS);
        // Gün 19 (Gün 18 denetimi önerisi): "kim hangi müşteriyi aradı" da denetimde. Terimin kendisi yazılmaz (IBAN ya da
        // kullanıcı adı: kişisel veri); uzunluğu ve bulunan hesapların iç kimlikleri yeter.
        audit.record("ADMIN_ACCOUNT_SEARCH", currentUser.currentUser().getUsername(), auditSearchDetail(trimmed, found));
        return found;
    }

    static String auditSearchDetail(String query, List<Account> found) {
        String ids = String.join(",", found.stream().map(a -> a.getId().toString()).toList());
        String detail = "queryLength=" + query.length() + ", results=" + found.size() + ", accounts=" + ids;
        return detail.length() > 500 ? detail.substring(0, 497) + "..." : detail;
    }

    /** Gün 18: gerekçe zorunlu ve denetim kaydına yazılır (kim, ne zaman, hangi hesap, NEDEN). */
    @Transactional
    public Account freeze(String iban, String reason) {
        Account account = locked(iban);
        account.freeze();
        // audit_logs.detail kuralı: IBAN MASKELİ (V1 şeması); log/denetim kaydı kişisel veri deposu olmasın
        audit.recordInTransaction("ACCOUNT_FREEZE", currentUser.currentUser().getUsername(),
                auditDetail(account, reason));
        return accounts.save(account);
    }

    @Transactional
    public Account unfreeze(String iban, String reason) {
        Account account = locked(iban);
        account.activate();
        audit.recordInTransaction("ACCOUNT_UNFREEZE", currentUser.currentUser().getUsername(),
                auditDetail(account, reason));
        return accounts.save(account);
    }

    /**
     * Gün 15 fix-2: maskeli IBAN tek başına hesabı kesin tanımlamaz (aynı son 4 hane); denetçi için hesabın iç kimliği
     * (UUID, kişisel veri değil) de yazılır. Gün 18: gerekçe tek satıra indirilir (satır sonuyla sahte kayıt
     * eklenemesin, log injection) ve DB sütununa (500) sığacak şekilde kesilir.
     */
    static String auditDetail(Account account, String reason) {
        String oneLine = reason == null ? "" : reason.replaceAll("\\p{Cntrl}+", " ").strip();
        String safeReason = oneLine.length() > 200 ? oneLine.substring(0, 200) : oneLine;
        return "account=" + account.getId() + ", iban=" + IbanMask.mask(account.getIban()) + ", reason=" + safeReason;
    }

    private Account locked(String iban) {
        String canonical = Account.canonicalIban(iban);
        accounts.lockForUpdate(List.of(canonical));
        return accounts.findById(canonical).orElseThrow(() -> new AccountNotFoundException(canonical));
    }
}
