package com.nearbite.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nearbite.user.User;
import com.nearbite.user.UserRole;
import io.jsonwebtoken.JwtException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(new AuthProperties(
            "nearbite-unit-test-secret-key-at-least-32-bytes",
            900, 30, 300, 3, 5, 900, 30, 20, 900));

    @Test
    void generatesAndParsesAccessTokenClaims() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPhone("+919876543210");
        user.setName("Karthik");
        user.setRole(UserRole.CUSTOMER);
        user.setLanguage("ta");

        String jwt = jwtService.generateAccessToken(user);
        AuthenticatedUser parsed = jwtService.parseAndVerify(jwt);

        assertThat(parsed.userId()).isEqualTo(user.getId());
        assertThat(parsed.phone()).isEqualTo("+919876543210");
        assertThat(parsed.role()).isEqualTo(UserRole.CUSTOMER);
        assertThat(parsed.language()).isEqualTo("ta");
    }

    @Test
    void rejectsTamperedToken() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPhone("+919876543210");
        user.setName("Karthik");
        user.setRole(UserRole.CUSTOMER);

        String jwt = jwtService.generateAccessToken(user);
        String tampered = jwt.substring(0, jwt.length() - 4) + "XXXX";

        assertThatThrownBy(() -> jwtService.parseAndVerify(tampered))
                .isInstanceOf(JwtException.class);
    }
}
