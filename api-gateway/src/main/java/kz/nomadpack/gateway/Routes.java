package kz.nomadpack.gateway;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.*;
import org.springframework.web.server.WebFilter;
import org.springframework.core.annotation.Order;

@Configuration
class Routes {
    @Bean
    RouteLocator services(RouteLocatorBuilder routes,
            @Value("${IDENTITY_URL:http://identity-service:8081}") String identity,
            @Value("${GEAR_URL:http://gear-catalog-service:8080}") String gear,
            @Value("${EXPEDITION_URL:http://expedition-service:8080}") String expedition,
            @Value("${RENTAL_URL:http://rental-service:8080}") String rental) {
        return routes.routes()
            .route("identity", r -> r.path("/api/auth/**", "/api/users/**", "/api/admin/**").uri(identity))
            .route("identity-v1", r -> r.path("/api/v1/auth/**", "/api/v1/users/**", "/api/v1/admin/**")
                    .filters(f -> f.stripPrefix(2).prefixPath("/api")).uri(identity))
            .route("gear", r -> r.path("/api/v1/gear/**", "/api/v1/wardrobe/**").uri(gear))
            .route("expedition", r -> r.path("/api/v1/expeditions/**").uri(expedition))
            .route("rental", r -> r.path("/api/v1/rentals/**").uri(rental)).build();
    }

    @Bean
    @Order(-200)
    WebFilter correlationId() {
        return (exchange, chain) -> {
            String supplied = exchange.getRequest().getHeaders().getFirst("X-Correlation-Id");
            String id = supplied != null && supplied.matches("[A-Za-z0-9._-]{1,64}")
                    ? supplied : UUID.randomUUID().toString();
            exchange.getResponse().getHeaders().set("X-Correlation-Id", id);
            var request = exchange.getRequest().mutate().headers(h -> h.set("X-Correlation-Id", id)).build();
            return chain.filter(exchange.mutate().request(request).build());
        };
    }
}
