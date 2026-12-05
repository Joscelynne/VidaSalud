package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.dto.ErrorResponse;
import cl.duoc.vidasalud.bff.exception.AmqpValidationException;
import cl.duoc.vidasalud.bff.exception.QueueNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.stream.Collectors;

/**
 * Manejador global de excepciones para el BFF VidaSalud.
 * Estandariza respuestas de error con formato ErrorResponse, protegiendo información sensible.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String validationErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));

        log.warn("Error de validación en [{}]: {}", request.getRequestURI(), validationErrors);

        String uri = request.getRequestURI() != null ? request.getRequestURI() : "";
        boolean isAmqpRoute = uri.startsWith("/api/admin/amqp");
        String errorCode = isAmqpRoute ? null : "VALIDATION_ERROR";

        if (isAmqpRoute) {
            for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
                String field = fieldError.getField();
                Object rejectedValue = fieldError.getRejectedValue();
                String code = fieldError.getCode();

                boolean isEmpty = rejectedValue == null || (rejectedValue instanceof String str && str.isBlank());
                if ("name".equals(field) || "queueName".equals(field) || "exchangeName".equals(field)
                        || "destination".equals(field) || "exchange".equals(field)) {
                    if (isEmpty || "NotBlank".equals(code) || "NotEmpty".equals(code) || "NotNull".equals(code)) {
                        errorCode = "AMQP_EMPTY_NAME";
                        break;
                    } else if ("Pattern".equals(code)) {
                        errorCode = "AMQP_INVALID_CHARACTERS";
                        break;
                    }
                } else if ("type".equals(field) && "Pattern".equals(code)) {
                    errorCode = "AMQP_UNSUPPORTED_EXCHANGE_TYPE";
                    break;
                } else if ("destinationType".equals(field)) {
                    errorCode = "AMQP_INVALID_DESTINATION_TYPE";
                    break;
                }
            }
        }

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(HttpStatus.BAD_REQUEST.value())
                .error("Bad Request")
                .message("Validación fallida: " + validationErrors)
                .path(request.getRequestURI())
                .errorCode(errorCode)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatus(ResponseStatusException ex, HttpServletRequest request) {
        int statusCode = ex.getStatusCode().value();
        HttpStatus resolved = HttpStatus.resolve(statusCode);
        String errorText = resolved != null ? resolved.getReasonPhrase() : ex.getStatusCode().toString();
        String message = ex.getReason() != null ? ex.getReason() : errorText;

        log.warn("Error HTTP [{}] en [{}]: {}", statusCode, request.getRequestURI(), message);

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(statusCode)
                .error(errorText)
                .message(message)
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(ex.getStatusCode()).body(response);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("Argumento inválido en [{}]: {}", request.getRequestURI(), ex.getMessage());

        String errorCode = null;
        if (ex.getMessage() != null) {
            String msgLower = ex.getMessage().toLowerCase();
            if (msgLower.contains("vacío") || msgLower.contains("vacio") || msgLower.contains("espacios en blanco")) {
                errorCode = "AMQP_EMPTY_NAME";
            }
        }

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(HttpStatus.BAD_REQUEST.value())
                .error("Bad Request")
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .errorCode(errorCode)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(QueueNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleQueueNotFound(QueueNotFoundException ex, HttpServletRequest request) {
        log.warn("Recurso AMQP no encontrado en [{}]: {}", request.getRequestURI(), ex.getMessage());

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(HttpStatus.NOT_FOUND.value())
                .error("Not Found")
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(AmqpValidationException.class)
    public ResponseEntity<ErrorResponse> handleAmqpValidation(AmqpValidationException ex, HttpServletRequest request) {
        log.warn("Error de validación AMQP [{}] en [{}]: {}", ex.getErrorCode(), request.getRequestURI(), ex.getMessage());

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(ex.getHttpStatus().value())
                .error(ex.getHttpStatus().getReasonPhrase())
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .errorCode(ex.getErrorCode())
                .build();

        return ResponseEntity.status(ex.getHttpStatus()).body(response);
    }

    @ExceptionHandler({AmqpConnectException.class, AmqpException.class})
    public ResponseEntity<ErrorResponse> handleAmqpException(AmqpException ex, HttpServletRequest request) {
        log.error("Error de comunicación con el broker RabbitMQ en [{}]: {}", request.getRequestURI(), ex.getMessage());

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(HttpStatus.SERVICE_UNAVAILABLE.value())
                .error("Service Unavailable")
                .message("El broker de mensajería RabbitMQ no se encuentra disponible")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void handleAccessDenied(AccessDeniedException ex) {
        // Re-lanzar para que CustomAccessDeniedHandler de Spring Security capture la excepción
        throw ex;
    }

    @ExceptionHandler(AuthenticationException.class)
    public void handleAuthenticationException(AuthenticationException ex) {
        // Re-lanzar para que CustomAuthenticationEntryPoint capture la excepción
        throw ex;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneralException(Exception ex, HttpServletRequest request) {
        log.error("Excepción no controlada en [{}]: {}", request.getRequestURI(), ex.getMessage(), ex);

        ErrorResponse response = ErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .error("Internal Server Error")
                .message("Ocurrió un error interno en el servidor")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
