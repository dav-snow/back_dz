package app.security;

import app.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String UNCONFIGURED = "!";

    private final JdbcClient jdbc;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final String password;

    public AdminBootstrap(JdbcClient jdbc, AuthService authService, PasswordEncoder passwordEncoder,
                          @Value("${ADMIN_PASSWORD:}") String password) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password.isEmpty()) {
            return;
        }
        boolean needsPassword = jdbc.sql("""
                select exists(select 1 from app_users where id = :id and password_hash = :unconfigured)
                """)
                .param("id", ADMIN_ID)
                .param("unconfigured", UNCONFIGURED)
                .query(Boolean.class).single();
        if (!needsPassword) {
            return;
        }

        authService.checkPassword(password);
        jdbc.sql("""
                update app_users
                set password_hash = :hash, enabled = true, version = version + 1
                where id = :id and password_hash = :unconfigured
                """)
                .param("hash", passwordEncoder.encode(password))
                .param("id", ADMIN_ID)
                .param("unconfigured", UNCONFIGURED)
                .update();
    }
}
