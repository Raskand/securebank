package com.securebank.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Çapraz kur hesabı (Spring'siz). Beklenen değerler: 16 anlamlı hane HALF_EVEN bölme, 8 haneye HALF_EVEN. */
class FxPairTest {

    /** ECB, 14.12.2026: 1 EUR = 1.0754 USD = 55.0944 TRY = 7.1966 CNY */
    private static final Map<String, BigDecimal> ECB = Map.of(
            "USD", new BigDecimal("1.0754"), "TRY", new BigDecimal("55.0944"), "CNY", new BigDecimal("7.1966"));

    @Test
    void dogrudanVeCaprazKurlar() {
        assertThat(FxPair.EUR_TRY.rateFrom(ECB)).contains(new BigDecimal("55.09440000"));
        assertThat(FxPair.USD_TRY.rateFrom(ECB)).contains(new BigDecimal("51.23154175"));
        assertThat(FxPair.USD_EUR.rateFrom(ECB)).contains(new BigDecimal("0.92988655"));
        assertThat(FxPair.CNY_TRY.rateFrom(ECB)).contains(new BigDecimal("7.65561515"));
        assertThat(FxPair.CNY_EUR.rateFrom(ECB)).contains(new BigDecimal("0.13895451"));
    }

    @Test
    void kaynaktanIstenenParaBirimleriCiftlerdenTuretilir() {
        assertThat(FxPair.SOURCE_SYMBOLS).isEqualTo("USD,TRY,GBP,CHF,CNY,JPY,CAD");
        assertThat(FxPair.values()).hasSize(12);
        assertThat(FxPair.EUR_USD.rateFrom(ECB)).contains(new BigDecimal("1.07540000"));
    }

    @Test
    void eksikParaBirimindeBos() {
        assertThat(FxPair.CNY_TRY.rateFrom(Map.of("TRY", new BigDecimal("55.0944")))).isEmpty();
    }

    @Test
    void sonsuzOndalikliBolmeHataVermez() {
        // 1 ÷ 3: ölçeksiz divide() ArithmeticException atardı
        assertThat(FxPair.USD_EUR.rateFrom(Map.of("USD", new BigDecimal("3")))).contains(new BigDecimal("0.33333333"));
    }
}
