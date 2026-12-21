package de.fourteen.notes.erinnerungen.web;

import de.fourteen.notes.erinnerungen.domain.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps the failures of the domain of Erinnerungen to HTTP statuses. */
@RestControllerAdvice(basePackages = "de.fourteen.notes.erinnerungen.web")
class ErinnerungenExceptionHandler {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handle(DomainException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage()));
    }
}
