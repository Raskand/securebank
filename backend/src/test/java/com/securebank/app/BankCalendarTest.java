package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * Gün 14 refactor: bankacılık takvimi, sabit saatle (Spring'siz). Gün 12 denetiminin önerdiği ay sınırı testi: UTC'de
 * 31 Aralık 21:30, İstanbul'da 1 Ocak 00:30.
 */
class BankCalendarTest {

    private final BankCalendar calendar =
            new BankCalendar(Clock.fixed(Instant.parse("2026-12-31T21:30:00Z"), ZoneOffset.UTC));

    @Test
    void gunVeAyTurkiyeSaatineGore() {
        assertThat(calendar.today()).isEqualTo(LocalDate.parse("2027-01-01"));
        assertThat(calendar.currentMonth()).isEqualTo(YearMonth.parse("2027-01"));
    }

    @Test
    void gunAraligiIkiUcDahilYariAcik() {
        var range = calendar.days(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"));
        // İstanbul gece yarısı = önceki gün 21:00 UTC
        assertThat(range.start()).isEqualTo(Instant.parse("2026-11-30T21:00:00Z"));
        assertThat(range.endExclusive()).isEqualTo(Instant.parse("2026-12-31T21:00:00Z"));
    }

    @Test
    void acikUclar() {
        var range = calendar.days(null, null);
        assertThat(range.start()).isEqualTo(Instant.EPOCH);
        assertThat(range.endExclusive()).isEqualTo(BankCalendar.FAR_FUTURE);
    }

    @Test
    void tersAralik400() {
        assertThatThrownBy(() -> calendar.days(LocalDate.parse("2026-12-31"), LocalDate.parse("2026-12-01")))
                .isInstanceOf(InvalidDateRangeException.class);
    }
}
