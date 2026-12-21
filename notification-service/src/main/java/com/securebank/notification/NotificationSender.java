package com.securebank.notification;

/** Bildirimin gideceği kanal (SMS, e-posta, push). Gün 18'de sadece log; gerçek sağlayıcı bu arayüzün arkasına girer. */
public interface NotificationSender {

    void send(TransferCompleted event);
}
