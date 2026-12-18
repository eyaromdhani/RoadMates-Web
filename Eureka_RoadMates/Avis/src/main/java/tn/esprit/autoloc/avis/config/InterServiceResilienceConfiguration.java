package tn.esprit.autoloc.avis.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Configuration
public class InterServiceResilienceConfiguration {

    @Bean
    RetryRegistry retryRegistry(
            @Value("${reviews.resilience.retry.max-attempts:2}") int maxAttempts,
            @Value("${reviews.resilience.retry.wait-ms:250}") long waitMillis) {
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(maxAttempts)
                .waitDuration(Duration.ofMillis(waitMillis))
                .retryOnException(InterServiceResilienceConfiguration::isTransientFailure)
                .build();
        return RetryRegistry.of(config);
    }

    @Bean
    CircuitBreakerRegistry circuitBreakerRegistry(
            @Value("${reviews.resilience.circuit.sliding-window-size:10}") int windowSize,
            @Value("${reviews.resilience.circuit.minimum-calls:5}") int minimumCalls,
            @Value("${reviews.resilience.circuit.failure-rate-threshold:50}") float failureRate,
            @Value("${reviews.resilience.circuit.open-state-wait-ms:10000}") long openWaitMillis,
            @Value("${reviews.resilience.circuit.half-open-calls:3}") int halfOpenCalls) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(windowSize)
                .minimumNumberOfCalls(minimumCalls)
                .failureRateThreshold(failureRate)
                .waitDurationInOpenState(Duration.ofMillis(openWaitMillis))
                .permittedNumberOfCallsInHalfOpenState(halfOpenCalls)
                .recordException(InterServiceResilienceConfiguration::isRemoteFailure)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    TimeLimiterRegistry timeLimiterRegistry(
            @Value("${reviews.resilience.timeout-ms:9000}") long timeoutMillis) {
        TimeLimiterConfig config = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofMillis(timeoutMillis))
                .cancelRunningFuture(true)
                .build();
        return TimeLimiterRegistry.of(config);
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService interServiceExecutor(
            @Value("${reviews.resilience.executor.threads:8}") int threads,
            @Value("${reviews.resilience.executor.queue-capacity:100}") int queueCapacity) {
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(name = "dashboardExecutor", destroyMethod = "shutdown")
    ThreadPoolExecutor dashboardExecutor(
            @Value("${reviews.dashboard.executor.threads:8}") int threads) {
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(threads),
                new ThreadPoolExecutor.AbortPolicy());
    }

    private static boolean isTransientFailure(Throwable throwable) {
        if (throwable instanceof feign.FeignException feignException) {
            return feignException.status() >= 500;
        }
        return throwable instanceof feign.RetryableException
                || throwable instanceof ConnectException
                || throwable instanceof SocketTimeoutException
                || throwable instanceof InterServiceCallTimeoutException;
    }

    private static boolean isRemoteFailure(Throwable throwable) {
        return isTransientFailure(throwable);
    }
}
