package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.core.model.Account;
import java.util.UUID;

/**
 * Gün 9: hesap DTO'su. Entity/alan nesnesi ({@link Account}) dışarı çıkmaz:
 * <ul>
 *   <li>İç alanlar (sahibin şifre özeti, {@code @Version}, lazy ilişkiler) yanlışlıkla JSON'a girmez.</li>
 *   <li>Sözleşme sabit kalır: alan modeli değişince API kırılmaz, değişiklik burada bilinçli yapılır.</li>
 *   <li>Lazy ilişki JSON'a yazılırken {@code LazyInitializationException} ya da N+1 olmaz (Gün 10–11).</li>
 * </ul>
 * Önyüz karşılığı: {@code AccountSchema} (frontend/src/domain/account.ts).
 */
public record AccountResponse(
        UUID id, String iban, String ownerName, String currency, MoneyResponse balance, String status) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getIban(),
                account.getOwner().getUsername(),
                account.getCurrency().getCurrencyCode(),
                MoneyResponse.from(account.getBalance()),
                account.getStatus().name());
    }
}
