package com.nearbite.user;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.common.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    public record UpdateLanguageRequest(
            @Pattern(regexp = "^(ta|en)$", message = "Language must be 'ta' or 'en'")
            String language
    ) {
    }

    public record LanguageResponse(String language) {
    }

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @PatchMapping("/me/language")
    @Transactional
    public ResponseEntity<LanguageResponse> updateLanguage(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateLanguageRequest request) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        user.setLanguage(request.language());
        userRepository.save(user);
        return ResponseEntity.ok(new LanguageResponse(user.getLanguage()));
    }
}
