package tn.iteam.apigateway.filters;


import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple rate limiting filter
 * For production, consider using Redis-based rate limiting
 */
@Component
public class RateLimitGatewayFilterFactory extends AbstractGatewayFilterFactory<RateLimitGatewayFilterFactory.Config> {
    private final ConcurrentHashMap<String, AtomicInteger> requestCounts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastResetTimes = new ConcurrentHashMap<>();

    public RateLimitGatewayFilterFactory() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config){
        return (exchange, chain) ->{
            String userId = exchange.getRequest().getQueryParams().getFirst("X-User-Username");
            if(userId == null){
                userId = exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
            }
            long currentTime = System.currentTimeMillis();
            long lastReset = lastResetTimes.getOrDefault(userId, currentTime);

            // Reset counter if window has passed
            if (currentTime - lastReset > config.getWindowSize() * 1000L){
                requestCounts.put(userId, new AtomicInteger(0));
                lastResetTimes.put(userId, currentTime);
            }
            AtomicInteger count = requestCounts.computeIfAbsent(userId, k -> new AtomicInteger(0));
            if (count.incrementAndGet() > config.getMaxRequests()){
                exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                return exchange.getResponse().setComplete();
            }
            return chain.filter(exchange);
        };
    }

    public static class Config {
        private int maxRequests = 100; // max reuest per window
        private int windowSize = 60; // Window size in seconds
        public int getMaxRequests() {
            return maxRequests;
        }
        public void setMaxRequests(int maxRequests) {
            this.maxRequests = maxRequests;
        }
        public int getWindowSize() {
            return windowSize;
        }
        public void setWindowSize(int windowSize) {
            this.windowSize = windowSize;
        }
    }
}
