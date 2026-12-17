package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.IbanMask;
import com.securebank.core.repository.AccountRepository;
import com.securebank.persistence.AuthAuditLog;
import java.util.List;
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

    @Transactional
    public Account freeze(String iban) {
        Account account = locked(iban);
        account.freeze();
        // audit_logs.detail kuralı: IBAN MASKELİ (V1 şeması); log/denetim kaydı kişisel veri deposu olmasın
        audit.recordInTransaction("ACCOUNT_FREEZE", currentUser.currentUser().getUsername(),
                auditDetail(account));
        return accounts.save(account);
    }

    @Transactional
    public Account unfreeze(String iban) {
        Account account = locked(iban);
        account.activate();
        audit.recordInTransaction("ACCOUNT_UNFREEZE", currentUser.currentUser().getUsername(), auditDetail(account));
        return accounts.save(account);
    }

    /**
     * Gün 15 fix-2: maskeli IBAN tek başına hesabı kesin tanımlamaz (aynı son 4 hane); denetçi için hesabın iç kimliği
     * (UUID, kişisel veri değil) de yazılır.
     */
    private static String auditDetail(Account account) {
        return "account=" + account.getId() + ", iban=" + IbanMask.mask(account.getIban());
    }

    private Account locked(String iban) {
        String canonical = Account.canonicalIban(iban);
        accounts.lockForUpdate(List.of(canonical));
        return accounts.findById(canonical).orElseThrow(() -> new AccountNotFoundException(canonical));
    }
}
