package com.securebank.api.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.security.AuthExceptions.AuthUnavailableException;
import com.securebank.security.AuthExceptions.RefreshInvalidException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Gün 15 fix (Gün 14 denetimi önerisi): kod → HTTP durumu eşlemesi; satır silinse yanıt sessizce 422 olurdu. */
class ApiExceptionHandlerStatusTest {

    @Test
    void altyapiHatasi503() {
        assertThat(ApiExceptionHandler.statusOf(new AuthUnavailableException(null)))
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void gecersizRefresh401() {
        assertThat(ApiExceptionHandler.statusOf(new RefreshInvalidException())).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
