package com.securebank.api.transfer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.securebank.app.IdempotencyInProgressException;
import com.securebank.app.TooManyTransfersException;
import com.securebank.app.TransferApplicationService;
import com.securebank.config.SecurityConfig;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.repository.UserRepository;
import com.securebank.security.JwtService;
import com.securebank.security.TokenBlacklist;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Gün 17: transfer ucunun HTTP sözleşmesi: anahtar zorunlu, 429 + Retry-After, 409 işlem sürüyor. */
@WebMvcTest(TransferController.class)
@Import(SecurityConfig.class)
class TransferControllerWebMvcTest {

    private static final String BODY = """
            {"fromIban":"TR330006100519786457841326","toIban":"TR640006200000000012345678",
             "amount":{"amount":"10.00","currency":"TRY"}}""";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TransferApplicationService transfers;
    @MockitoBean
    JwtService jwt;
    @MockitoBean
    TokenBlacklist blacklist;
    @MockitoBean
    UserRepository users;
    @MockitoBean
    UserDetailsService userDetailsService;

    @BeforeEach
    void token() {
        User customer = User.create("aras", "{noop}x", Role.CUSTOMER);
        when(jwt.verify("t")).thenReturn(Optional.of(new JwtService.Claims(customer.getId(), "jti",
                Instant.now().plusSeconds(900), List.of("CUSTOMER"), "sid")));
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));
    }

    private ResultActions send(String key) throws Exception {
        var request = post("/api/transfers").header("Authorization", "Bearer t")
                .contentType(MediaType.APPLICATION_JSON).content(BODY);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }

    @Test
    void anahtarYoksa400VeServisCagrilmaz() throws Exception {
        send(null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        verify(transfers, never()).transfer(anyString(), any(), any());
    }

    @Test
    void sinirAsilinca429VeRetryAfter() throws Exception {
        when(transfers.transfer(anyString(), any(), any())).thenThrow(new TooManyTransfersException(Duration.ofSeconds(42)));

        send("k-1").andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(42));
    }

    @Test
    void ayniAnahtarlaIlkIstekSurerken409() throws Exception {
        when(transfers.transfer(anyString(), any(), any())).thenThrow(new IdempotencyInProgressException());

        send("k-1").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));
    }
}
