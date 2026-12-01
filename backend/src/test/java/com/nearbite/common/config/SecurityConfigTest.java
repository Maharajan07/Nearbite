package com.nearbite.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SecurityConfigTest {

    @Test
    void prodCspConnectSrcAllowsWssOnlyWhileDevAllowsWs() throws Exception {
        String prodCsp = SecurityConfig.buildApiCsp(true);
        assertThat(prodCsp).contains("connect-src 'self' wss:");
        assertThat(prodCsp).doesNotContain("ws:");

        String devCsp = SecurityConfig.buildApiCsp(false);
        assertThat(devCsp).contains("connect-src 'self' ws: wss:");

        Path nginxConf = Path.of("..", "frontend", "nginx.prod.conf");
        if (Files.exists(nginxConf)) {
            String conf = Files.readString(nginxConf);
            assertThat(conf).contains("connect-src 'self' wss:;");
            assertThat(conf).doesNotContain(" ws:");
        }
    }
}
