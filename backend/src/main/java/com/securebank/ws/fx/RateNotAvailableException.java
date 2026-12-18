package com.securebank.ws.fx;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/**
 * Gün 17: istenen çift için kur yok. SOAP'ta hata HTTP durum koduyla değil, gövdede bir {@code <soap:Fault>} ile
 * döner (HTTP 500). {@code FaultCode.CLIENT}: hata isteğin kendisinde (bilinmeyen çift), sunucuda değil.
 */
@SoapFault(faultCode = FaultCode.CLIENT)
public class RateNotAvailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RateNotAvailableException(String from, String to) {
        super("Kur bulunamadı: " + from + "/" + to);
    }
}
