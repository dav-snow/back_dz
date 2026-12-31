package app.web;

import app.domain.AppUser;
import app.security.AppUserPrincipal;
import app.service.AuthService;
import app.web.dto.RegisterRequest;
import app.web.dto.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Регистрация и проверка текущей учётной записи. Вход выполняется через
 * HTTP Basic: заголовок Authorization с логином и паролем проверяется Spring
 * Security на каждом запросе (сервер без состояния).
 */
@RestController
@RequestMapping(value = "/auth", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest body) {
        AppUser user = authService.register(body.username(), body.password());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.of(user));
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return UserResponse.of(principal.getUser());
    }
}
