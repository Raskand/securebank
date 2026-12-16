package com.securebank.app;

import com.securebank.config.CoreConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.stereotype.Component;

/**
 * Gün 14 refactor: bankacılık takvimi. "Bugün", "bu ay" ve "şu günler arası" hesapları tek yerde, Türkiye saatine göre.
 *
 * <p>Önce: {@code AccountApplicationService} gün aralığını iki ayrı metotta elle hesaplıyordu, "bu ay" bilgisini
 * {@code DailyLimitPolicy.today()}'den alıyordu (aylık özetin limit politikasına tesadüfi bağımlılığı; Gün 12
 * denetimi). Şimdi ikisi de bu sınıfa bağlı; saat {@link Clock}'tan geldiği için testte sabitlenebilir.
 *
 * <p><b>Neden önemli?</b> Sunucu UTC'de çalışır: 31 Aralık 21:30 UTC, İstanbul'da 1 Ocak 00:30'dur. "Bugünün limiti"
 * ya da "bu ayın özeti" UTC'ye göre hesaplansa gece yarısından sonraki 3 saat yanlış güne/aya yazılırdı.
 */
@Component
public class BankCalendar {

    /** Açık uçlu aralığın sonu: "bitiş verilmedi" = çok uzak gelecek (PostgreSQL TIMESTAMPTZ sınırı içinde). */
    static final Instant FAR_FUTURE = Instant.parse("9999-12-31T00:00:00Z");

    private final Clock clock;

    public BankCalendar(Clock clock) {
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(CoreConfig.BANK_ZONE));
    }

    public YearMonth currentMonth() {
        return YearMonth.from(today());
    }

    /**
     * [from, to] günleri (iki uç dahil) → [from 00:00, to+1 00:00) anları. Uç verilmezse açık: başlangıç yoksa EPOCH,
     * bitiş yoksa {@link #FAR_FUTURE}.
     *
     * @throws InvalidDateRangeException from, to'dan sonraysa
     */
    public InstantRange days(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidDateRangeException();
        }
        Instant start = from != null ? startOf(from) : Instant.EPOCH;
        Instant end = to != null ? startOf(to.plusDays(1)) : FAR_FUTURE;
        return new InstantRange(start, end);
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(CoreConfig.BANK_ZONE).toInstant();
    }

    /** Yarı açık zaman aralığı: start dahil, endExclusive hariç (SQL'de {@code >= ? AND < ?}). */
    public record InstantRange(Instant start, Instant endExclusive) {
    }
}
