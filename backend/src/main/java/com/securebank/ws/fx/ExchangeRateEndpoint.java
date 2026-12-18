package com.securebank.ws.fx;

import com.securebank.market.MarketDataStore;
import com.securebank.market.MarketDataStore.StoredRate;
import com.securebank.ws.fx.schema.GetExchangeRateRequest;
import com.securebank.ws.fx.schema.GetExchangeRateResponse;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

/**
 * Gün 17: SOAP kur servisi. {@code POST /ws}, gövde {@code <GetExchangeRateRequest>}; sözleşme
 * {@code xsd/exchange-rates.xsd}, WSDL {@code /ws/exchangeRates.wsdl}.
 *
 * <p>{@code @PayloadRoot}: REST'teki URL eşlemesinin karşılığı. SOAP'ta tek URL var; hangi metodun çalışacağını gövdenin
 * kök elemanı (namespace + ad) belirler. İstek ve yanıt sınıfları XSD'den üretilir (JAXB): XML ↔ nesne dönüşümünü
 * Spring-WS yapar.
 *
 * <p>Kaynak: saatlik toplanan kur tablosu ({@code fx_rates}). Tablo çiftleri tek yönde tutar (USD→TRY); ters yön
 * (TRY→USD) 1 ÷ kur. Gerçek bir bankada bu servis hazine/merkez bankası sistemindedir; uygulama onu bir istemci
 * olarak çağırır ({@link ExchangeRateClient}).
 */
@Endpoint
public class ExchangeRateEndpoint {

    public static final String NAMESPACE = "http://securebank.com/ws/fx";
    private static final int SCALE = 8;

    private final MarketDataStore store;
    private final Clock clock;
    private final Duration maxAge;

    /**
     * @param maxAge Gün 17 fix (denetim): kurun en fazla yaşı. Toplayıcı haftalarca dursa da en son kur "güncel" sayılıp
     *               işlem görüyordu. Hafta sonu ve bayramlarda kaynak yayın yapmaz; varsayılan 5 gün bunu kapsar.
     *               Daha eski kur yoksa sayılır (Fault): döviz işlemi 503 ile durur, eski kurla para hareket etmez.
     */
    public ExchangeRateEndpoint(MarketDataStore store, Clock clock,
            @Value("${securebank.fx.max-rate-age:5d}") Duration maxAge) {
        this.store = store;
        this.clock = clock;
        this.maxAge = maxAge;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetExchangeRateRequest")
    @ResponsePayload
    public GetExchangeRateResponse getExchangeRate(@RequestPayload GetExchangeRateRequest request) {
        String from = request.getFrom();
        String to = request.getTo();
        StoredRate rate = from.equals(to)
                ? new StoredRate(BigDecimal.ONE, LocalDate.now(), "IDENTITY")
                : direct(from, to).or(() -> inverse(from, to))
                        .orElseThrow(() -> new RateNotAvailableException(from, to));

        GetExchangeRateResponse response = new GetExchangeRateResponse();
        response.setFrom(from);
        response.setTo(to);
        response.setRate(rate.rate().setScale(SCALE, RoundingMode.HALF_EVEN));
        response.setRateDate(xmlDate(rate.date()));
        response.setSource(rate.source());
        return response;
    }

    private Optional<StoredRate> direct(String from, String to) {
        return store.latestRate(from, to).filter(this::fresh);
    }

    private boolean fresh(StoredRate rate) {
        LocalDate oldest = LocalDate.ofInstant(clock.instant().minus(maxAge), ZoneOffset.UTC);
        return !rate.date().isBefore(oldest);
    }

    /** TRY→USD = 1 ÷ (USD→TRY). DECIMAL64 ile böl: ölçeksiz bölme 1 ÷ 3 gibi sonsuz ondalıkta istisna atar. */
    private Optional<StoredRate> inverse(String from, String to) {
        return store.latestRate(to, from).filter(this::fresh).map(r -> new StoredRate(
                BigDecimal.ONE.divide(r.rate(), MathContext.DECIMAL64), r.date(), r.source()));
    }

    private static javax.xml.datatype.XMLGregorianCalendar xmlDate(LocalDate date) {
        try {
            return DatatypeFactory.newInstance().newXMLGregorianCalendar(date.toString());
        } catch (DatatypeConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }
}
