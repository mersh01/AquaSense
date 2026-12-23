package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingPeriodAlreadyClosedException;
import com.aquasense.billing.application.BillingPeriodNotOpenForInvoiceException;
import com.aquasense.billing.application.DuplicateInvoiceForPeriodException;
import com.aquasense.billing.application.InvoiceAlreadyCancelledException;
import com.aquasense.billing.application.InvoiceHasPaymentsException;
import com.aquasense.billing.application.InvoiceAdjustmentNotPendingException;
import com.aquasense.billing.application.InvoiceAdjustmentSelfApprovalException;
import com.aquasense.billing.application.InvoiceNotAdjustableException;
import com.aquasense.billing.application.UnknownInvoiceAdjustmentException;
import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.billing.api.InvoiceNotPayableForPaymentException;
import com.aquasense.billing.application.InvalidRebillReferenceException;
import com.aquasense.billing.application.InvalidTariffException;
import com.aquasense.billing.application.RebillReferenceAlreadyUsedException;
import com.aquasense.billing.application.TariffNotEffectiveException;
import com.aquasense.billing.application.UnknownBillingDeviceException;
import com.aquasense.billing.application.BulkIssuanceJobNotResumableException;
import com.aquasense.billing.application.UnknownBulkIssuanceJobException;
import com.aquasense.device.api.NoActiveMeterOnConnectionException;
import com.aquasense.device.api.UnknownServiceConnectionException;
import com.aquasense.platform.api.UnknownBillingPeriodException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(
        basePackageClasses = {
            BillingPeriodController.class,
            TariffPlanController.class,
            BillingChargePreviewController.class,
            BillingIssuanceExceptionController.class,
            BillingBulkIssuanceJobController.class,
            InvoiceController.class
        })
public class BillingApiExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.invalid_request"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    @ExceptionHandler({
        UnknownBillingPeriodException.class,
        UnknownTariffPlanException.class,
        UnknownInvoiceException.class,
        UnknownInvoiceAdjustmentException.class,
        UnknownBulkIssuanceJobException.class,
        UnknownBillingDeviceException.class,
        UnknownServiceConnectionException.class,
        NoActiveMeterOnConnectionException.class
    })
    ResponseEntity<ProblemDetail> handleNotFound(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.not_found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler({
        DuplicateInvoiceForPeriodException.class,
        BillingPeriodAlreadyClosedException.class,
        InvoiceAlreadyCancelledException.class,
        InvoiceHasPaymentsException.class,
        RebillReferenceAlreadyUsedException.class,
        InvoiceAdjustmentNotPendingException.class,
        BulkIssuanceJobNotResumableException.class
    })
    ResponseEntity<ProblemDetail> handleConflict(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.conflict"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler(InvoiceAllocationExceedsBalanceDueException.class)
    ResponseEntity<ProblemDetail> handleAllocationExceedsBalance(
            InvoiceAllocationExceedsBalanceDueException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.allocation_exceeds_balance"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(InvoiceNotPayableForPaymentException.class)
    ResponseEntity<ProblemDetail> handleInvoiceNotOpenForPayment(
            InvoiceNotPayableForPaymentException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.invoice_not_payable"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(InvoiceAdjustmentSelfApprovalException.class)
    ResponseEntity<ProblemDetail> handleAdjustmentSelfApproval(
            InvoiceAdjustmentSelfApprovalException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.adjustment_self_approval"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(InvoiceNotAdjustableException.class)
    ResponseEntity<ProblemDetail> handleInvoiceNotAdjustable(
            InvoiceNotAdjustableException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.invoice_not_adjustable"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(BillingPeriodNotOpenForInvoiceException.class)
    ResponseEntity<ProblemDetail> handlePeriodNotOpen(
            BillingPeriodNotOpenForInvoiceException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.period_not_open"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler({
        InvalidTariffException.class,
        TariffNotEffectiveException.class,
        InvalidRebillReferenceException.class
    })
    ResponseEntity<ProblemDetail> handleTariff(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/billing.tariff_invalid"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }
}