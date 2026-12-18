package com.securebank.ws.fx;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

/**
 * Gün 17: WSDL. {@code MessageDispatcherServlet}'i (SOAP'ın DispatcherServlet'i) Spring Boot kurar,
 * {@code spring.webservices.path=/ws}. Burada yalnızca WSDL: bean adı ({@code exchangeRates}) adresi belirler,
 * {@code /ws/exchangeRates.wsdl}. WSDL elle yazılmıyor; XSD'deki {@code ...Request}/{@code ...Response} çiftlerinden
 * üretiliyor (types, message, portType, binding, service bölümleri).
 */
@Configuration(proxyBeanMethods = false)
public class WebServiceConfig {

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
}
