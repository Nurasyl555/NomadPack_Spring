package kz.nomadpack.gateway;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.http.*;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import reactor.core.publisher.Mono;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
class GatewaySecurity {
    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        ServerAuthenticationEntryPoint unauthorized = (exchange, error) -> {
            var response = exchange.getResponse();
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
            byte[] body = """
                    {"type":"about:blank","title":"Unauthorized","status":401}
                    """.getBytes(StandardCharsets.UTF_8);
            return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
        };
        return http.csrf(c -> c.disable()).cors(Customizer.withDefaults())
            .authorizeExchange(a -> a.pathMatchers(HttpMethod.GET, "/", "/index.html", "/swagger-ui/**",
                    "/openapi/*.json", "/webjars/swagger-ui/5.32.0/**").permitAll()
                .pathMatchers("/actuator/health/**", "/actuator/prometheus").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                        "/api/v1/auth/register", "/api/v1/auth/login",
                        "/api/auth/forgot-password", "/api/auth/reset-password",
                        "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password").permitAll()
                .anyExchange().authenticated())
            .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized))
            .oauth2ResourceServer(o -> o.authenticationEntryPoint(unauthorized).jwt(j -> {})).build();
    }
}
