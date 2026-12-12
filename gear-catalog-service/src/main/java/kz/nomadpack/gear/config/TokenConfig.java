package kz.nomadpack.gear.config;

import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.*;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableConfigurationProperties(CatalogSecurityProperties.class)
class TokenConfig {
    @Bean
    SecretKeySpec signingKey(CatalogSecurityProperties properties) {
        return new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
    @Bean
    JwtDecoder decoder(SecretKeySpec key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("nomadpack"));
        return decoder;
    }
}
