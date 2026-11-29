package com.nearbite.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nearbite.common.error.ApiException;
import org.junit.jupiter.api.Test;

class TextSanitizerTest {

    @Test
    void stripsHtmlTagsAndControlCharacters() {
        String cleaned = TextSanitizer.sanitize("  <b>Ghee</b> <script>alert(1)</script> Roast\u0007  ", 100);
        assertThat(cleaned).isEqualTo("Ghee alert(1) Roast");
    }

    @Test
    void enforcesMaxLength() {
        assertThatThrownBy(() -> TextSanitizer.sanitize("a".repeat(121), 120))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsEmptyRequiredText() {
        assertThatThrownBy(() -> TextSanitizer.sanitizeRequired("   <b></b> ", 2, 50, "Hotel name"))
                .isInstanceOf(ApiException.class);
    }
}
