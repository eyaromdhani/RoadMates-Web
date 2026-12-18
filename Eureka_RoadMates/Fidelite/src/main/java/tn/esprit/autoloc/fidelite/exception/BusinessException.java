package tn.esprit.autoloc.fidelite.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Erreur metier ou d'integration, traduite en reponse HTTP par {@link ApiExceptionHandler}. */
@Getter
public class BusinessException extends RuntimeException {
    private final HttpStatus status;

    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
