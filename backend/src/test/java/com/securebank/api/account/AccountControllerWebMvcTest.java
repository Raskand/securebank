package com.securebank.api.account;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.securebank.api.admin.AdminController;
import com.securebank.app.AccountApplicationService;
import com.securebank.app.AdminAccountService;
import com.securebank.config.SecurityConfig;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.repository.UserRepository;
import com.securebank.security.JwtService;
import com.securebank.security.TokenBlacklist;
import java.time.Instant;
import java.util.Currency;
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

/**
 * Gün 16: web katmanı slice testi. {@code @WebMvcTest} SADECE MVC altyapısını (controller, {@code @RestControllerAdvice},
 * Jackson, validation) kurar; servisler, repository'ler, DB ve Redis YOK. Controller'ın bağımlılıkları
 * {@code @MockitoBean} ile sahte (Boot 3.4+'te {@code @MockBean}'in yerini aldı; artık Spring Framework'te).
 *
 * <p>Gerçek güvenlik zinciri {@code @Import(SecurityConfig.class)} ile geliyor: slice {@code @Configuration}
 * sınıflarımızı taramaz, import etmeseydik Boot'un varsayılan güvenliği (HTTP Basic + CSRF) devreye girer ve 401/403
 * testleri bizim kurallarımızı değil onu sınardı. JWT doğrulaması da sahte: token'ın kriptografisi
 * {@code JwtServiceTest}'in konusu, burada "geçerli token → kullanıcı → yetki kuralları" zinciri sınanıyor.
 *
 * <p>Neden {@code @SpringBootTest} değil? Bağlam saniyeler yerine yüz milisaniyelerde kalkar ve hata yeri nettir:
 * bu test kırılırsa sorun HTTP ↔ DTO çevirisinde ya da güvenlik kuralındadır, SQL'de değil.
 */
@WebMvcTest(controllers = {AccountController.class, AdminController.class})
@Import(SecurityConfig.class)
class AccountControllerWebMvcTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    /** Kontrol basamakları geçerli örnek IBAN */
    private static final String IBAN = "TR330006100519786457841326";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountApplicationService accounts;
    @MockitoBean
    AdminAccountService adminAccounts;
    @MockitoBean
    JwtService jwt;
    @MockitoBean
    TokenBlacklist blacklist;
    @MockitoBean
    UserRepository users;
    /** SecurityConfig'teki AuthenticationManager için; bu testte giriş yapılmıyor. */
    @MockitoBean
    UserDetailsService userDetailsService;

    private final User customer = User.create("aras", "{noop}x", Role.CUSTOMER);

    @BeforeEach
    void customerToken() {
        when(jwt.verify("musteri-token")).thenReturn(Optional.of(new JwtService.Claims(customer.getId(), "jti-1",
                Instant.now().plusSeconds(900), List.of("CUSTOMER"), "sid-1")));
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));
    }

    @Test
    void hesapAcma201LocationVeTutarString() throws Exception {
        when(accounts.open(TRY)).thenReturn(Account.open(IBAN, customer, TRY));

        mvc.perform(post("/api/accounts").header("Authorization", "Bearer musteri-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"currency\":\"TRY\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/accounts/" + IBAN)))
                .andExpect(jsonPath("$.iban").value(IBAN))
                .andExpect(jsonPath("$.balance.amount").isString()) // tutar JSON'da string (BigDecimal kaybı yok)
                .andExpect(jsonPath("$.balance.currency").value("TRY"));
    }

    @Test
    void paraBirimiYoksa400VeServisCagrilmaz() throws Exception {
        mvc.perform(post("/api/accounts").header("Authorization", "Bearer musteri-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(accounts, never()).open(any());
    }

    @Test
    void bozukJson400() throws Exception {
        mvc.perform(post("/api/accounts").header("Authorization", "Bearer musteri-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"currency\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(accounts, never()).open(any());
    }

    @Test
    void tokenYoksa401VeWwwAuthenticate() throws Exception {
        mvc.perform(get("/api/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void gecersizToken401() throws Exception {
        mvc.perform(get("/api/accounts").header("Authorization", "Bearer sahte"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void iptalEdilmisToken401() throws Exception {
        when(blacklist.isRevoked("jti-1", "sid-1")).thenReturn(true);

        mvc.perform(get("/api/accounts").header("Authorization", "Bearer musteri-token"))
                .andExpect(status().isUnauthorized());
        verify(accounts, never()).myAccounts();
    }

    @Test
    void musteriAdminUcuna403VeServisCagrilmaz() throws Exception {
        mvc.perform(post("/api/admin/accounts/" + IBAN + "/freeze").header("Authorization", "Bearer musteri-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(adminAccounts, never()).freeze(any(), any());
    }
}
