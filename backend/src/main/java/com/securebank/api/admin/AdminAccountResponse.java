package com.securebank.api.admin;

import com.securebank.core.model.Account;
import java.util.UUID;

/**
 * Gün 18: yönetici arama sonucu. Müşteri DTO'sundan ({@code AccountResponse}) farkı: bakiye YOK (dondurma kararı için
 * gerekmez; veri minimizasyonu), sahibin kullanıcı adı var (aramanın ikinci ölçütü). IBAN tam: işlem ucuna o gider;
 * önyüz tabloda maskeli gösterir.
 */
public record AdminAccountResponse(UUID id, String iban, String ownerUsername, String currency, String status) {

    public static AdminAccountResponse from(Account account) {
        return new AdminAccountResponse(account.getId(), account.getIban(), account.getOwner().getUsername(),
                account.getCurrency().getCurrencyCode(), account.getStatus().name());
    }
}
