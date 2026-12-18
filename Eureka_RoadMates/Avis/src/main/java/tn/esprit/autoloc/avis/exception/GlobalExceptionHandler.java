package tn.esprit.autoloc.avis.exception;

import feign.FeignException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        Map<String, String> errors = new TreeMap<>();
        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return validationError(errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException e) {
        Map<String, String> errors = new TreeMap<>();
        e.getConstraintViolations().forEach(violation ->
                errors.put(violation.getPropertyPath().toString(), violation.getMessage()));
        return validationError(errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleMalformedRequest(HttpMessageNotReadableException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", "Requête invalide");
        body.put("message", "Le corps de la requête est absent ou mal formé");
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(BookingNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleBookingNotFound(BookingNotFoundException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.NOT_FOUND.value());
        body.put("error", HttpStatus.NOT_FOUND.getReasonPhrase());
        body.put("message", e.getMessage());
        body.put("limite", "Le MS Réservation renvoie 500 aussi bien pour une réservation absente que pour certaines erreurs internes ; ce statut est donc interprété ici comme une réservation introuvable.");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(RemoteServiceUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handleRemoteServiceUnavailable(
            RemoteServiceUnavailableException e) {
        HttpStatus status = HttpStatus.SERVICE_UNAVAILABLE;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", e.getMessage());
        body.put("appel", e.getServiceName() + " " + e.getOperation());
        body.put("statutRecu", "aucune réponse");
        body.put("detail", e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        return ResponseEntity.status(status).body(body);
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Map<String, Object>> handleFeign(FeignException e) {
        boolean notFound = e.status() == 404;
        HttpStatus status = notFound ? HttpStatus.NOT_FOUND : HttpStatus.SERVICE_UNAVAILABLE;

        String target = e.request() != null
                ? e.request().httpMethod() + " " + e.request().url()
                : "inconnu";
        String upstreamStatus = e.status() > 0 ? String.valueOf(e.status()) : "aucune réponse";

        log.error("Appel inter-MS en échec : {} -> statut reçu : {} -> {}",
                target, upstreamStatus, e.getMessage());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", notFound
                ? "Ressource introuvable dans un autre microservice"
                : "Un microservice requis est indisponible ou a renvoyé une erreur");
        body.put("appel", target);
        body.put("statutRecu", upstreamStatus);
        body.put("detail", e.getMessage());
        return ResponseEntity.status(status).body(body);
    }

    private ResponseEntity<Map<String, Object>> validationError(Map<String, String> errors) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", "Requête invalide");
        body.put("message", "Les données envoyées ne respectent pas les règles de validation");
        body.put("erreurs", errors);
        return ResponseEntity.badRequest().body(body);
    }
}
