package com.securebank.api.account;

import com.securebank.api.common.CurrencyCode;
import jakarta.validation.constraints.NotNull;

/**
 * Hesap açma isteği. Sahibi istekte YOK: oturumdaki kullanıcıdan gelir (Gün 13). İstekte {@code ownerId} olsaydı
 * istemci başkası adına hesap açabilirdi (mass assignment / IDOR).
 */
public record OpenAccountRequest(@NotNull CurrencyCode currency) {}
