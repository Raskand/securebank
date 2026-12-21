package com.securebank.ws.fx;

import com.securebank.app.FxQuote;
import com.securebank.app.FxRateUnavailableException;
import com.securebank.ws.fx.schema.GetExchangeRateRequest;
import com.securebank.ws.fx.schema.GetExchangeRateResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.ws.WebServiceException;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

/**
 * Gün 17: SOAP kur servisinin istemcisi ("Consuming a SOAP web service"). {@link WebServiceTemplate}, REST'teki
 * {@code RestClient}'ın SOAP karşılığı: nesneyi XML'e çevirir (JAXB marshaller), SOAP zarfına (envelope) koyar,
 * HTTP POST eder, yanıtı nesneye çevirir. {@code <soap:Fault>} gelirse {@code SoapFaultClientException} fırlatır.
 *
 * <p>Adres {@code securebank.fx.soap-url}; boşsa uygulamanın kendi {@code /ws}'i (bu projede sunucu da biz). Gerçekte
 * başka bir sistem: zaman aşımları bu yüzden açık. Bağlantı 2 sn, okuma 5 sn: kur servisi yavaşsa transfer isteği
 * de sonsuza dek beklemesin (varsayılan HttpURLConnection zaman aşımı SONSUZ).
 */
@Component
public class ExchangeRateClient {

    private final WebServiceTemplate template;
    private final String configuredUrl;
    private final Environment environment;

    public ExchangeRateClient(@Value("${securebank.fx.soap-url:}") String configuredUrl, Environment environment) {
        this.configuredUrl = configuredUrl;
        this.environment = environment;
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(GetExchangeRateRequest.class.getPackageName());
        try {
            marshaller.afterPropertiesSet();
        } catch (Exception e) {
            throw new IllegalStateException("JAXB bağlamı kurulamadı", e);
        }
        HttpUrlConnectionMessageSender sender = new HttpUrlConnectionMessageSender();
        sender.setConnectionTimeout(Duration.ofSeconds(2));
        sender.setReadTimeout(Duration.ofSeconds(5));
        this.template = new WebServiceTemplate(marshaller);
        this.template.setMessageSender(sender);
    }

    public FxQuote getRate(String from, String to) {
        GetExchangeRateRequest request = new GetExchangeRateRequest();
        request.setFrom(from);
        request.setTo(to);
        try {
            GetExchangeRateResponse response = (GetExchangeRateResponse) template.marshalSendAndReceive(url(), request);
            return new FxQuote(response.getFrom(), response.getTo(), response.getRate(),
                    response.getRateDate().toGregorianCalendar().toZonedDateTime().toLocalDate(), response.getSource());
        } catch (SoapFaultClientException e) {
            // Gün 19: servis ÇALIŞIYOR ve "bu çiftin kuru yok" dedi: iş sonucu. Devre kesicide hata sayılmaz.
            throw new FxRateUnavailableException(from, to, e, false);
        } catch (WebServiceException e) {
            // Bağlantı hatası, zaman aşımı, 5xx: teknik arıza. Devre kesici bunları sayar.
            throw new FxRateUnavailableException(from, to, e, true);
        }
    }

    /** Kendi sunucumuz: port test ortamında rastgele (RANDOM_PORT), bu yüzden çağrı anında okunur. */
    private String url() {
        if (!configuredUrl.isBlank()) {
            return configuredUrl;
        }
        String port = environment.getProperty("local.server.port", environment.getProperty("server.port", "8080"));
        return "http://localhost:" + port + "/ws";
    }
}
