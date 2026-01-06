package tn.iteam.apigateway.filters;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tn.iteam.common.security.JwtUtil;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class JwtGatewayFilterFactoryTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private GatewayFilterChain chain;

    private JwtGatewayFilterFactory filterFactory;

    @BeforeEach
    void setUp() {
        filterFactory = new JwtGatewayFilterFactory(jwtUtil);
    }

    @Test
    void shouldAllowRequestWithValidToken() {
        // Given
        String validToken = "valid.jwt.token";
        String username = "testuser";
        String role = "ROLE_USER";

        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/bills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken)
                .build();

        ServerWebExchange exchange = MockServerWebExchange.from(request);

        when(jwtUtil.isTokenExpired(validToken)).thenReturn(false);
        when(jwtUtil.extractUsername(validToken)).thenReturn(username);
        when(jwtUtil.extractRole(validToken)).thenReturn(role);
        when(chain.filter(any())).thenReturn(Mono.empty());

        // When
        GatewayFilter filter = filterFactory.apply(new JwtGatewayFilterFactory.Config());
        Mono<Void> result = filter.filter(exchange, chain);

        // Then
        StepVerifier.create(result)
                .verifyComplete();

        verify(jwtUtil).isTokenExpired(validToken);
        verify(jwtUtil).extractUsername(validToken);
        verify(jwtUtil).extractRole(validToken);
        verify(chain).filter(any());
    }

    @Test
    void shouldRejectRequestWithoutAuthorizationHeader() {
        // Given
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/bills")
                .build();

        ServerWebExchange exchange = MockServerWebExchange.from(request);

        // When
        GatewayFilter filter = filterFactory.apply(new JwtGatewayFilterFactory.Config());
        Mono<Void> result = filter.filter(exchange, chain);

        // Then
        StepVerifier.create(result)
                .verifyComplete();

        assert exchange.getResponse().getStatusCode() == HttpStatus.UNAUTHORIZED;
        verify(chain, never()).filter(any());
    }

    @Test
    void shouldRejectRequestWithExpiredToken() {
        // Given
        String expiredToken = "expired.jwt.token";

        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/bills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken)
                .build();

        ServerWebExchange exchange = MockServerWebExchange.from(request);

        when(jwtUtil.isTokenExpired(expiredToken)).thenReturn(true);

        // When
        GatewayFilter filter = filterFactory.apply(new JwtGatewayFilterFactory.Config());
        Mono<Void> result = filter.filter(exchange, chain);

        // Then
        StepVerifier.create(result)
                .verifyComplete();

        assert exchange.getResponse().getStatusCode() == HttpStatus.UNAUTHORIZED;
        verify(jwtUtil).isTokenExpired(expiredToken);
        verify(chain, never()).filter(any());
    }

    @Test
    void shouldRejectRequestWithInvalidTokenFormat() {
        // Given
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/bills")
                .header(HttpHeaders.AUTHORIZATION, "InvalidFormat token")
                .build();

        ServerWebExchange exchange = MockServerWebExchange.from(request);

        // When
        GatewayFilter filter = filterFactory.apply(new JwtGatewayFilterFactory.Config());
        Mono<Void> result = filter.filter(exchange, chain);

        // Then
        StepVerifier.create(result)
                .verifyComplete();

        assert exchange.getResponse().getStatusCode() == HttpStatus.UNAUTHORIZED;
        verify(chain, never()).filter(any());
    }

    @Test
    void shouldRejectRequestWhenTokenParsingThrowsException() {
        // Given
        String invalidToken = "invalid.jwt.token";

        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/bills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + invalidToken)
                .build();

        ServerWebExchange exchange = MockServerWebExchange.from(request);

        when(jwtUtil.isTokenExpired(invalidToken)).thenThrow(new RuntimeException("Invalid token"));

        // When
        GatewayFilter filter = filterFactory.apply(new JwtGatewayFilterFactory.Config());
        Mono<Void> result = filter.filter(exchange, chain);

        // Then
        StepVerifier.create(result)
                .verifyComplete();

        assert exchange.getResponse().getStatusCode() == HttpStatus.UNAUTHORIZED;
        verify(chain, never()).filter(any());
    }


}
