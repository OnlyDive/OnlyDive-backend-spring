package com.onlydive.onlydive.exceptions;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.validation.FieldError;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.http.ResponseEntity.status;

@ControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(SpringOnlyDiveException.class)
    public ResponseEntity<Object> handleSpringOnlyDiveException(SpringOnlyDiveException e) {
        return status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(getErrorsMap(e.getMessage()));
    }
    @ExceptionHandler(SpringOnlyDiveWebStatusException.class)
    public ResponseEntity<Object> handleSpringOnlyDiveWebStatusException(SpringOnlyDiveWebStatusException e) {
        return status(e.getStatus())
                .body(getErrorsMap(e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> handleIllegalArgumentException(IllegalArgumentException e) {
        return status(HttpStatus.NOT_FOUND)
                .body(getErrorsMap(e.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> handleAuthenticationException(AuthenticationException e) {
        return status(HttpStatus.UNAUTHORIZED)
                .body(getErrorsMap(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, List<String>>> handleValidationErrors(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult().getFieldErrors()
                .stream().map(FieldError::getDefaultMessage).toList();
        return new ResponseEntity<>(getErrorsMap(errors), new HttpHeaders(), HttpStatus.BAD_REQUEST);
    }

    // e.g. a path variable that is not a valid UUID
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Object> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return status(HttpStatus.BAD_REQUEST)
                .body(getErrorsMap("Invalid value for " + e.getName()));
    }

    // missing or malformed JSON body
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Object> handleNotReadable(HttpMessageNotReadableException e) {
        return status(HttpStatus.BAD_REQUEST)
                .body(getErrorsMap("Invalid request body"));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException e) {
        return status(HttpStatus.BAD_REQUEST)
                .body(getErrorsMap(e.getConstraintViolations().stream()
                        .map(ConstraintViolation::getMessage).toList()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Object> handleTooLarge(MaxUploadSizeExceededException e) {
        return status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(getErrorsMap("File is too large (max 10 MB)"));
    }

    private Map<String, List<String>> getErrorsMap(String error) {
        return getErrorsMap(List.of(error));
    }
    private Map<String, List<String>> getErrorsMap(List<String> errors) {
        Map<String, List<String>> errorResponse = new HashMap<>();
        errorResponse.put("errors", errors);
        return errorResponse;
    }
//    @ExceptionHandler(RuntimeException.class)
//    public ResponseEntity<Object> handleRuntimeException(RuntimeException e) {
//        return status(HttpStatus.INTERNAL_SERVER_ERROR)
//                .body(e.getMessage());
//    }
}
