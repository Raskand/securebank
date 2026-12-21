package com.securebank.api.fx;

import com.securebank.api.common.ApiException;
import com.securebank.api.common.MoneyResponse;
import com.securebank.app.FxQuote;
import com.securebank.app.FxRateService;
import com.securebank.core.money.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gün 17: dövizli transfer önizlemesi. Önyüz "100 USD → 3.450,00 TL (1 USD = 34,50 TL)" gösterir; kur transferde
 * kullanılanla aynı kaynaktan ve aynı önbellekten (5 dk) gelir.
 */
@RestController
@RequestMapping("/api/fx")
@Tag(name = "Kurlar")
public class FxController {

    /** Hesap açılabilen para birimleri (DB CHECK ile aynı) */
    private static final Set<String> SUPPORTED = Set.of("TRY", "USD", "EUR");

    private final FxRateService rates;

    public FxController(FxRateService rates) {
        this.rates = rates;
    }

    @GetMapping("/quote")
    @Operation(summary = "Kur ve karşı tutar", description = "Kaynak SOAP kur servisi, Redis'te 5 dk önbellek. "
            + "Kur alınamazsa 503 FX_RATE_UNAVAILABLE.")
    public FxQuoteResponse quote(@RequestParam String from, @RequestParam String to,
            @RequestParam(required = false) String amount) {
        if (!SUPPORTED.contains(from) || !SUPPORTED.contains(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_CURRENCY",
                    "Desteklenen para birimleri: " + String.join(", ", SUPPORTED.stream().sorted().toList()));
        }
        FxQuote quote = rates.rate(from, to);
        MoneyResponse given = null;
        MoneyResponse converted = null;
        if (amount != null && !amount.isBlank()) {
            Money money = parse(amount, from);
            given = MoneyResponse.from(money);
            converted = MoneyResponse.from(quote.convert(money));
        }
        return new FxQuoteResponse(quote.from(), quote.to(), quote.rate().toPlainString(),
                quote.rateDate().toString(), given, converted, FxQuoteResponse.staleFlag(quote.fallback()));
    }

    private static Money parse(String amount, String currency) {
        try {
            Money money = Money.of(amount, currency);
            if (!money.isPositive()) {
                throw new IllegalArgumentException("pozitif değil");
            }
            return money;
        } catch (IllegalArgumentException e) { // NumberFormatException de bunun alt sınıfı
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Geçersiz tutar: " + amount);
        }
    }
}
