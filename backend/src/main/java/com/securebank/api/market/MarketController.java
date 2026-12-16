package com.securebank.api.market;

import com.securebank.market.MarketQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Piyasa verisi (ui-refactors-2). Giriş gerekir (SecurityConfig'te permitAll değil). Veri kullanıcıya özel değil ve
 * saatte bir değişir: {@code Cache-Control: private, max-age=60} tarayıcının kısa süre tekrar sormamasına izin verir
 * ("private": ara proxy'ler saklamasın, yanıt kimlik doğrulamalı bir istekten geliyor).
 */
@RestController
@RequestMapping("/api/markets")
@Tag(name = "Piyasalar")
public class MarketController {

    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofSeconds(60)).cachePrivate();

    private final MarketQueryService markets;

    public MarketController(MarketQueryService markets) {
        this.markets = markets;
    }

    @GetMapping("/fx")
    @Operation(summary = "Döviz kurları",
            description = "USD/TRY, EUR/TRY, USD/EUR, CNY/TRY, CNY/EUR: son kur, değişim ve son 30 günün geçmişi. "
                    + "Kaynak ECB (günlük referans kur); saatlik toplanır, DB'den okunur.")
    public ResponseEntity<FxBoardResponse> fx() {
        return ResponseEntity.ok().cacheControl(CACHE).body(markets.fx());
    }

    @GetMapping("/stocks")
    @Operation(summary = "BIST 100 hisseleri",
            description = "Son fiyat, günlük değişim, hacim ve son 30 günün kapanışları. Saatlik toplanır, DB'den "
                    + "okunur.")
    public ResponseEntity<StockBoardResponse> stocks() {
        return ResponseEntity.ok().cacheControl(CACHE).body(markets.stocks());
    }
}
