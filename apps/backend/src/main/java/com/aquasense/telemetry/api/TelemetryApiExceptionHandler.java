package com.aquasense.telemetry.api;

import com.aquasense.platform.api.UnknownBillingPeriodException;
import com.aquasense.device.api.NoActiveMeterOnConnectionException;
import com.aquasense.device.api.UnknownServiceConnectionException;
import com.aquasense.shared.exception.ApiProblems;
import com.aquasense.telemetry.application.InvalidTelemetryException;
import com.aquasense.telemetry.application.UnknownDeviceException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(basePackageClasses = {TelemetryController.class, TelemetrySimulatorController.class})
public class TelemetryApiExceptionHandler {

    @ExceptionHandler(InvalidTelemetryException.class)
    ResponseEntity<ProblemDetail> handleInvalidTelemetry(InvalidTelemetryException ex, HttpServletRequest request) {
        String detail = ex.failureDetail() + " [" + ex.failureCode() + "]";
        return ApiProblems.entity(
                HttpStatus.BAD_REQUEST,
                "telemetry.invalid",
                ex.failureCode() == null ? "TELEMETRY_INVALID" : ex.failureCode(),
                detail,
                Map.of("failureCode", ex.failureCode() == null ? "" : ex.failureCode()),
                request);
    }

    @ExceptionHandler(UnknownDeviceException.class)
    ResponseEntity<ProblemDetail> handleUnknownDevice(UnknownDeviceException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "telemetry.device_not_found", ex.getMessage(), request);
    }

    @ExceptionHandler({
        UnknownServiceConnectionException.class,
        NoActiveMeterOnConnectionException.class,
        UnknownBillingPeriodException.class
    })
    ResponseEntity<ProblemDetail> handleConnectionScope(RuntimeException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "telemetry.connection_scope", ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.BAD_REQUEST, "telemetry.invalid_scope", ex.getMessage(), request);
    }
}
