package tn.iteam.apigateway.filters;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import tn.iteam.common.security.JwtUtil;



@Component
public class JwtGatewayFilterFactory extends AbstractGatewayFilterFactory<JwtGatewayFilterFactory.Config> {
    private final JwtUtil jwtUtil;

    public JwtGatewayFilterFactory(JwtUtil jwtUtil) {
        super(Config.class);
        this.jwtUtil = jwtUtil;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
            if (authHeader==null || !authHeader.startsWith("Bearer ")) {
                return onError(exchange,"Missing or Invalid Authorization header",HttpStatus.UNAUTHORIZED);
            }
            String token = authHeader.substring(7);
            try {
                if (jwtUtil.isTokenExpired(token)) {
                    return onError(exchange, "Token has expired", HttpStatus.UNAUTHORIZED);
                }
                // Extract username and role for downstream services
                String username = jwtUtil.extractUsername(token);
                String role = jwtUtil.extractRole(token);
                // Add user info to request headers for downstream services
                ServerWebExchange modifiedExchange = exchange.mutate()
                        .request(r -> r.header("X-User-Username", username)
                                .header("X-User-Role", role))
                        .build();
                return chain.filter(modifiedExchange);
            } catch (Exception e){
                return onError(exchange, "Invalid token: " + e.getMessage(), HttpStatus.UNAUTHORIZED);
            }
        };
    }

    private reactor.core.publisher.Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().add("Content-Type", "application/json");
        String errorResponse = String.format("{\"error\":\"%s\",\"message\":\"%s\"}", status.getReasonPhrase(), message);
        return exchange.getResponse().writeWith(
                reactor.core.publisher.Mono.just(exchange.getResponse().bufferFactory().wrap(errorResponse.getBytes()))
        );
    }


    public static class Config {
        // Configuration properties if needed
    }
}
