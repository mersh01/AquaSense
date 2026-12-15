package com.aquasense.telemetry.api;

import com.aquasense.telemetry.application.InvalidTelemetryException;
import com.aquasense.telemetry.application.UnknownDeviceException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
public class TelemetryApiExceptionHandler {

    @ExceptionHandler(InvalidTelemetryException.class)
    ResponseEntity<ProblemDetail> handleInvalidTelemetry(InvalidTelemetryException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/telemetry.invalid"));
        problem.setDetail(ex.failureDetail() + " [" + ex.failureCode() + "]");
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    @ExceptionHandler(UnknownDeviceException.class)
    ResponseEntity<ProblemDetail> handleUnknownDevice(UnknownDeviceException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/telemetry.device_not_found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }
}