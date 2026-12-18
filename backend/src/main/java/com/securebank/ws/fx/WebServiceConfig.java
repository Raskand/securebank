package com.securebank.ws.fx;

import java.util.List;
import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.WsConfigurer;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.SoapFaultDefinition;
import org.springframework.ws.soap.server.endpoint.SoapFaultMappingExceptionResolver;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

/**
 * Gün 17: WSDL. {@code MessageDispatcherServlet}'i (SOAP'ın DispatcherServlet'i) Spring Boot kurar,
 * {@code spring.webservices.path=/ws}. Burada yalnızca WSDL: bean adı ({@code exchangeRates}) adresi belirler,
 * {@code /ws/exchangeRates.wsdl}. WSDL elle yazılmıyor; XSD'deki {@code ...Request}/{@code ...Response} çiftlerinden
 * üretiliyor (types, message, portType, binding, service bölümleri).
 *
 * <p>Gün 17 fix (denetim): istek XSD'ye göre DOĞRULANIR ({@link PayloadValidatingInterceptor}). Önceden şema yalnızca
 * belgeydi: {@code <from>} olmayan istek endpoint'te NPE veriyor, varsayılan çözücü istisna mesajını anonim istemciye
 * {@code faultstring} olarak yazıyordu. Artık geçersiz istek Client fault alır; beklenmeyen hata da genel metinle
 * Server fault olur (iç ayrıntı log'da kalır).
 */
@Configuration(proxyBeanMethods = false)
public class WebServiceConfig implements WsConfigurer {

    @Bean(name = "exchangeRates")
    DefaultWsdl11Definition exchangeRatesWsdl(XsdSchema exchangeRatesSchema) {
        DefaultWsdl11Definition wsdl = new DefaultWsdl11Definition();
        wsdl.setPortTypeName("ExchangeRatesPort");
        wsdl.setLocationUri("/ws");
        wsdl.setTargetNamespace(ExchangeRateEndpoint.NAMESPACE);
        wsdl.setSchema(exchangeRatesSchema);
        return wsdl;
    }

    @Bean
    XsdSchema exchangeRatesSchema() {
        return new SimpleXsdSchema(new ClassPathResource("xsd/exchange-rates.xsd"));
    }

    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptors) {
        PayloadValidatingInterceptor validating = new PayloadValidatingInterceptor();
        validating.setXsdSchema(exchangeRatesSchema());
        validating.setValidateRequest(true);
        validating.setValidateResponse(false);
        try {
            validating.afterPropertiesSet(); // bean değil, elle kuruldu: şema doğrulayıcısını burada yükle
        } catch (Exception e) {
            throw new IllegalStateException("XSD doğrulayıcı kurulamadı", e);
        }
        interceptors.add(validating);
    }

    /**
     * Annotation'lı istisnalar ({@code @SoapFault}, ör. kur yok) kendi çözücüsünde kalır; geri kalan her şey burada
     * genel bir Server fault'a çevrilir. Varsayılan çözücü (SimpleSoapExceptionResolver) en düşük öncelikte ve
     * istisna mesajını olduğu gibi yazar; bu çözücü ondan önce çalışır.
     */
    @Bean
    SoapFaultMappingExceptionResolver genericSoapFaultResolver() {
        SoapFaultMappingExceptionResolver resolver = new SoapFaultMappingExceptionResolver();
        SoapFaultDefinition fault = new SoapFaultDefinition();
        fault.setFaultCode(SoapFaultDefinition.SERVER);
        fault.setFaultStringOrReason("Sunucu hatası. Lütfen daha sonra tekrar deneyin.");
        resolver.setDefaultFault(fault);
        resolver.setExceptionMappings(new Properties());
        resolver.setOrder(Ordered.LOWEST_PRECEDENCE - 1);
        return resolver;
    }
}
