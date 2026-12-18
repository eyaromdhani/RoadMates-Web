package tn.esprit.autoloc.avis.client;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.avis.config.InterServiceCallTimeoutException;
import tn.esprit.autoloc.avis.exception.RemoteServiceUnavailableException;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class InterServiceCallExecutor {

    private final RetryRegistry retryRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final TimeLimiterRegistry timeLimiterRegistry;
    private final ExecutorService interServiceExecutor;

    public <T> T execute(String serviceName, String operation, Supplier<T> call) {
        Supplier<T> timedCall = () -> executeWithTimeout(serviceName, operation, call);
        Supplier<T> retriedCall = Retry.decorateSupplier(retryRegistry.retry(serviceName), timedCall);
        Supplier<T> resilientCall = CircuitBreaker.decorateSupplier(
                circuitBreakerRegistry.circuitBreaker(serviceName), retriedCall);

        try {
            return resilientCall.get();
        } catch (CallNotPermittedException e) {
            throw new RemoteServiceUnavailableException(serviceName, operation, e);
        }
    }

    private <T> T executeWithTimeout(String serviceName, String operation, Supplier<T> call) {
        TimeLimiter timeLimiter = timeLimiterRegistry.timeLimiter(serviceName);
        try {
            return timeLimiter.executeFutureSupplier(
                    () -> CompletableFuture.supplyAsync(call, interServiceExecutor));
        } catch (TimeoutException e) {
            throw new InterServiceCallTimeoutException(serviceName, operation, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RemoteServiceUnavailableException(serviceName, operation, e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RejectedExecutionException) {
                throw new RemoteServiceUnavailableException(serviceName, operation, cause);
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new RemoteServiceUnavailableException(serviceName, operation, cause);
        } catch (RejectedExecutionException e) {
            throw new RemoteServiceUnavailableException(serviceName, operation, e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RemoteServiceUnavailableException(serviceName, operation, e);
        }
    }
}
