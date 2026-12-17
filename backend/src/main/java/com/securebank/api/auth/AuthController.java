package com.securebank.api.auth;

import com.securebank.app.CurrentUserProvider;
import com.securebank.core.model.User;
import com.securebank.security.AuthExceptions.RefreshInvalidException;
import com.securebank.security.AuthProperties;
import com.securebank.security.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gün 13: kayıt, giriş, çıkış, oturumdaki kullanıcı. Gün 15: JWT access + HttpOnly refresh cookie, {@code /refresh}.
 * Önyüz sözleşmesi: {@code frontend/src/domain/auth.ts}.
 *
 * <p><b>Refresh token neden cookie'de?</b> HttpOnly: JavaScript okuyamaz, XSS ile çalınamaz. Access token kısa ömürlü
 * ve bellekte (önyüz), refresh ise tarayıcının cookie kasasında. Sayfa yenilenince önyüz {@code /refresh} ile yeni
 * access token alır, kullanıcı yeniden giriş yapmaz.
 *
 * <p><b>Cookie'nin getirdiği CSRF riski</b> (tarayıcı cookie'yi kendiliğinden ekler) üç katmanla kapatılır:
 * {@code SameSite=Strict} (başka siteden gelen istekte cookie gönderilmez), {@code Path=/api/auth} (cookie sadece
 * buraya gider, para transferi uçlarına hiç gitmez) ve {@value #REFRESH_HEADER} başlığı zorunlu (HTML formu özel başlık
 * ekleyemez; başka bir origin'den {@code fetch} eklemek isterse CORS ön kontrolü reddeder).
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Kimlik doğrulama")
public class AuthController {

    public static final String REFRESH_COOKIE = "sb_refresh";
    public static final String REFRESH_HEADER = "X-SecureBank-Refresh";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService auth;
    private final CurrentUserProvider currentUser;
    private final AuthProperties properties;

    public AuthController(AuthService auth, CurrentUserProvider currentUser, AuthProperties properties) {
        this.auth = auth;
        this.currentUser = currentUser;
        this.properties = properties;
    }

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,50}$",
                    message = "3–50 karakter; harf, rakam, nokta, tire, alt çizgi") String username,
            @NotBlank @Size(max = 64) String password) {
        /** Şifre log'a düşmesin (record'un otomatik toString'i tüm alanları yazar). */
        @Override
        public String toString() {
            return "RegisterRequest[username=" + username + ", password=***]";
        }
    }

    public record LoginRequest(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 64) String password) {
        @Override
        public String toString() {
            return "LoginRequest[username=" + username + ", password=***]";
        }
    }

    /** Şifre özeti ASLA dışarı çıkmaz: entity değil, bu DTO. */
    public record UserResponse(UUID id, String username, String role) {
        static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getUsername(), user.getRole().name());
        }
    }

    public record LoginResponse(String accessToken, long expiresIn, UserResponse user) {
        @Override
        public String toString() {
            return "LoginResponse[user=" + user + ", accessToken=***]";
        }
    }

    @PostMapping("/register")
    @Operation(summary = "Kayıt ol", description = "Şifre politikası: 10–64 karakter ve en fazla 72 bayt (UTF-8; Türkçe "
            + "harfler 2 bayt), küçük/büyük harf, rakam, özel karakter, kullanıcı adını içermez. Rol her zaman CUSTOMER.")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        User user = auth.register(request.username(), request.password());
        return ResponseEntity.created(URI.create("/api/auth/me")).body(UserResponse.from(user));
    }

    @PostMapping("/login")
    @Operation(summary = "Giriş yap", description = "Gövdede 15 dk'lık JWT (accessToken), HttpOnly cookie'de 7 günlük "
            + "refresh token. Hatalı kimlik bilgisinde 401 (kullanıcı var mı yok mu belli değil). 5 hatalı denemeden "
            + "sonra 15 dk 423 + Retry-After.")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return withSession(auth.login(request.username(), request.password(), http.getRemoteAddr()));
    }

    /**
     * Gün 15: yeni access token (ve yeni refresh cookie'si; eskisi artık geçersiz). Geçersizse 401 REFRESH_INVALID ve
     * cookie silinir: önyüz "oturumun sona erdi" der.
     */
    @PostMapping("/refresh")
    @Operation(summary = "Oturumu yenile", description = "HttpOnly refresh cookie'si ve " + REFRESH_HEADER
            + " başlığı gerekir. Refresh token tek kullanımlıktır (rotasyon).")
    public ResponseEntity<?> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            @RequestHeader(REFRESH_HEADER) String marker) {
        try {
            return withSession(auth.refresh(refreshToken));
        } catch (RefreshInvalidException e) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
            problem.setTitle("Kimlik doğrulama gerekli");
            problem.setProperty("code", e.code());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearedCookie().toString())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }
    }

    /**
     * Çıkış: erişim token'ı (varsa, {@code jti}) ve oturumun tamamı ({@code sid}; süresi dolmuş ama imzalı access
     * token'dan ya da refresh kaydından bulunur) kara listeye, refresh token (varsa)
     * silinir, cookie temizlenir (refresh iptal edilemediyse temizlenmez, 503). Kimlik İSTEMEZ:
     * access token'ı süresi dolmuş bir oturum da çıkış yapıp refresh cookie'sini iptal edebilmeli.
     */
    @PostMapping("/logout")
    @Operation(summary = "Çıkış", description = "Oturumun tüm access ve refresh token'ları anında geçersiz "
            + "(jti + sid kara listede), refresh cookie silinir. Altyapı hatasında 503 ve cookie korunur.")
    public ResponseEntity<?> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        // Gün 15 fix-2: çıkış JwtAuthenticationFilter'dan MUAF (shouldNotFilter); token burada çözülür. Böylece Redis
        // kapalıyken filtre isteği 503'le kesip cookie temizliğini ve bağımsız iptalleri engellemez.
        String bearer = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length()).trim() : null;
        AuthService.LogoutOutcome outcome = auth.logout(bearer, refreshToken);
        if (outcome.complete()) {
            return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearedCookie().toString()).build();
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Çıkış tamamlanamadı. Lütfen tekrar dene.");
        problem.setTitle("Hizmet kullanılamıyor");
        problem.setProperty("code", "AUTH_UNAVAILABLE");
        var response = ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (outcome.refreshRevoked()) {
            // Refresh iptal edildi: cookie artık işe yaramaz, silinsin. Edilemediyse KALSIN: tekrar deneme onu iptal eder
            response.header(HttpHeaders.SET_COOKIE, clearedCookie().toString());
        }
        return response.body(problem);
    }

    private ResponseEntity<LoginResponse> withSession(AuthService.LoginResult result) {
        ResponseCookie cookie = refreshCookie(result.refreshToken(), properties.refreshTtl());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                // Token içeren yanıt hiçbir ara katmanda saklanmasın
                .cacheControl(CacheControl.noStore())
                .body(new LoginResponse(result.accessToken(), result.expiresIn().toSeconds(),
                        UserResponse.from(result.user())));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(properties.refreshCookieSecure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }

    private ResponseCookie clearedCookie() {
        return refreshCookie("", Duration.ZERO);
    }

    @GetMapping("/me")
    @Operation(summary = "Oturumdaki kullanıcı")
    public UserResponse me() {
        return UserResponse.from(currentUser.currentUser());
    }
}
