package de.hs_esslingen.provacasy_backend.exception;

import java.sql.SQLException;
import java.net.URI;

import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;

/**
 * Zentrale Fehlerbehandlung der REST-API.
 * Übersetzt fachliche und technische Exceptions in
 * standardisierte HTTP-Fehlerantworten nach RFC 9457.
 * Behandelt auch Datenbank- und Versionskonflikte.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Ungültige fachliche Eingaben als HTTP 400 zurückgeben
    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(
            InvalidRequestException ex) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                ex.getMessage()
        );
    }
    
    // Nicht gefundene Ressourcen als HTTP 404 zurückgeben
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(
            ResourceNotFoundException ex) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                ex.getMessage()
        );
    }

    // Konflikte bei parallelen Änderungen als HTTP 409 zurückgeben
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(
            ConflictException ex) {

        return createProblem(
                HttpStatus.CONFLICT,
                ex.getMessage()
        );
    }
 
    // Datenbank-Constraint-Verletzungen als HTTP 400 zurückgeben
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(
        ConstraintViolationException ex) {
        
        return createProblem(
                HttpStatus.BAD_REQUEST,
                ex.getMessage()
        );
}

    // Berechtigungsfehler als HTTP 403 zurückgeben
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(
            AccessDeniedException ex) {

        return createProblem(
                HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action."
        );
    }

    // Optimistic Locking-Fehler als HTTP 409 zurückgeben
    @ExceptionHandler({
        OptimisticLockingFailureException.class,
        OptimisticLockException.class
    })
    public ProblemDetail handleOptimisticLock() {

        return createProblem( 
                HttpStatus.CONFLICT,
                "The resource has been modified. Please reload and try again."
        );
    }

    // Datenbank-Constraint-Verletzungen als HTTP 409 zurückgeben
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex) {

        Throwable cause = ex;

        // Verschachtelte Exceptions bis zur eigentlichen SQL-Ursache durchsuchen
        while (cause != null) {
            if (cause instanceof SQLException sqlException
                    && "23P01".equals(sqlException.getSQLState())) {

                return handleConflict(new AbsenceOverlapException(
                        "The absence overlaps with an existing absence."
                ));
            }

            cause = cause.getCause();
        }

        // Unerwartete Datenbankfehler serverseitig protokollieren,
        // ohne interne technische Details an den Client weiterzugeben
        log.error("Unexpected database constraint violation", ex);

        return createProblem( 
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected database error occurred."
        );
    }

    // Erstellt eine standardisierte ProblemDetail-Fehlerantwort
    private ProblemDetail createProblem(
            HttpStatus status, String detail) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setType(URI.create("about:blank"));

        return problem;
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {

        if (body instanceof ProblemDetail problem
                && problem.getType() == null) {

            problem.setType(URI.create("about:blank"));
        }

        return super.createResponseEntity(
                body, headers, statusCode, request);
    }
}