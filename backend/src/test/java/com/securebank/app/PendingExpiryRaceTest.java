package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.TransactionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Gün 18 (Gün 17 fix denetimi, Sorun 1): süre sınırındaki onay ile süre aşımı iptali yarışırsa. Koşullu iptal
 * {@code false} döndüyse (onay önce commit etti) kullanıcıya "süresi doldu, para çıkmadı" denmemeli; işlemin GÜNCEL
 * durumu esas alınır. Yarış DB'de koşullu UPDATE ile zaten güvenli; bu test kullanıcıya dönen YANITI sınar.
 */
class PendingExpiryRaceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
    private static final Duration MAX_AGE = Duration.ofMinutes(10);

    private final TransferExecutor executor = mock(TransferExecutor.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final AccountApplicationService accounts = mock(AccountApplicationService.class);
    private final OtpService otp = mock(OtpService.class);
    private TransferApplicationService service;

    private final UUID id = UUID.randomUUID();
    private final Transaction expiredPending = new Transaction(id, "TR1", "TR2", Money.of("20000.00", "TRY"),
            TransactionStatus.PENDING_OTP, NOW.minus(MAX_AGE).minusSeconds(1));

    @BeforeEach
    void setUp() {
        when(accounts.ownedAccount(anyString())).thenReturn(mock(Account.class));
        service = new TransferApplicationService(executor, transactions, accounts, mock(IdempotencyStore.class),
                mock(IdempotencyRecords.class), mock(CurrentUserProvider.class), mock(TransferRateLimiter.class),
                mock(FxRateService.class), mock(OtpPolicy.class), otp, Clock.fixed(NOW, ZoneOffset.UTC), MAX_AGE);
    }

    @Test
    void onaySureAsimindanOnceCommitEttiyseTamamlanmisIslemDoner() {
        when(transactions.findById(id)).thenReturn(Optional.of(expiredPending),
                Optional.of(expiredPending.withStatus(TransactionStatus.COMPLETED)));
        when(executor.cancelPending(any())).thenReturn(false);

        Transaction result = service.confirm(id, "123456");

        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        verify(otp, never()).verify(any(), anyString()); // kod tüketilmez, ikinci kez para hareketi denenmez
        verify(executor, never()).completePending(any());
    }

    @Test
    void tamamlandiysaYeniKodIstegi409TransferNotPending() {
        when(transactions.findById(id)).thenReturn(Optional.of(expiredPending),
                Optional.of(expiredPending.withStatus(TransactionStatus.COMPLETED)));
        when(executor.cancelPending(any())).thenReturn(false);

        assertThatThrownBy(() -> service.resendOtp(id)).isInstanceOf(TransferNotPendingException.class);
        verify(otp, never()).issue(any());
    }

    @Test
    void iptalBizdeyseSuresiDoldu() {
        when(transactions.findById(id)).thenReturn(Optional.of(expiredPending));
        when(executor.cancelPending(any())).thenReturn(true);

        assertThatThrownBy(() -> service.confirm(id, "123456"))
                .isInstanceOfSatisfying(TransferCancelledException.class,
                        e -> assertThat(e.reason()).isEqualTo(TransferCancelledException.Reason.EXPIRED));
    }
}
