package kz.nomadpack.gear.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("nomadpack.catalog.security")
record CatalogSecurityProperties(String jwtSecret) {
    CatalogSecurityProperties {
        if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.codePointCount(0, jwtSecret.length()) < 32) {
            throw new IllegalArgumentException("JWT_SECRET requires at least 32 characters");
        }
    }

    @Override
    public String toString() {
        return "CatalogSecurityProperties[redacted]";
    }
}
