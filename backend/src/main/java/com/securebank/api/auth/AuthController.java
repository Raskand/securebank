package com.securebank.api.auth;

import com.securebank.app.CurrentUserProvider;
import com.securebank.core.model.User;
import com.securebank.security.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gün 13: kayıt, giriş, çıkış, oturumdaki kullanıcı. Önyüz sözleşmesi: {@code frontend/src/domain/auth.ts}. */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Kimlik doğrulama")
public class AuthController {

    private final AuthService auth;
    private final CurrentUserProvider currentUser;

    public AuthController(AuthService auth, CurrentUserProvider currentUser) {
        this.auth = auth;
        this.currentUser = currentUser;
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
    @Operation(summary = "Giriş yap", description = "Hatalı kimlik bilgisinde 401 (kullanıcı var mı yok mu belli "
            + "değil). 5 hatalı denemeden sonra 15 dk 423 + Retry-After.")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        var result = auth.login(request.username(), request.password(), http.getRemoteAddr());
        return new LoginResponse(result.accessToken(), result.expiresIn().toSeconds(), UserResponse.from(result.user()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Çıkış", description = "Token anında geçersiz olur (Redis'ten silinir).")
    public void logout(@RequestHeader("Authorization") String authorization) {
        auth.logout(authorization.replaceFirst("^Bearer ", "").trim());
    }

    @GetMapping("/me")
    @Operation(summary = "Oturumdaki kullanıcı")
    public UserResponse me() {
        return UserResponse.from(currentUser.currentUser());
    }
}
