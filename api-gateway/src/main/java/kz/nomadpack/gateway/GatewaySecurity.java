package kz.nomadpack.gateway;

import org.springframework.context.annotation.*;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
class GatewaySecurity {
    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        return http.csrf(c -> c.disable())
            .authorizeExchange(a -> a.pathMatchers("/actuator/health/**", "/actuator/prometheus",
                "/api/v1/auth/register", "/api/v1/auth/login").permitAll().anyExchange().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> {})).build();
    }
}
