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
import com.aquasense.shared.exception.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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
        return ApiProblems.entity(HttpStatus.BAD_REQUEST, "billing.invalid_request", ex.getMessage(), request);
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
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "billing.not_found", ex.getMessage(), request);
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
        return ApiProblems.entity(HttpStatus.CONFLICT, "billing.conflict", ex.getMessage(), request);
    }

    @ExceptionHandler(InvoiceAllocationExceedsBalanceDueException.class)
    ResponseEntity<ProblemDetail> handleAllocationExceedsBalance(
            InvoiceAllocationExceedsBalanceDueException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "billing.allocation_exceeds_balance", ex.getMessage(), request);
    }

    @ExceptionHandler(InvoiceNotPayableForPaymentException.class)
    ResponseEntity<ProblemDetail> handleInvoiceNotOpenForPayment(
            InvoiceNotPayableForPaymentException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "billing.invoice_not_payable", ex.getMessage(), request);
    }

    @ExceptionHandler(InvoiceAdjustmentSelfApprovalException.class)
    ResponseEntity<ProblemDetail> handleAdjustmentSelfApproval(
            InvoiceAdjustmentSelfApprovalException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "billing.adjustment_self_approval", ex.getMessage(), request);
    }

    @ExceptionHandler(InvoiceNotAdjustableException.class)
    ResponseEntity<ProblemDetail> handleInvoiceNotAdjustable(
            InvoiceNotAdjustableException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "billing.invoice_not_adjustable", ex.getMessage(), request);
    }

    @ExceptionHandler(BillingPeriodNotOpenForInvoiceException.class)
    ResponseEntity<ProblemDetail> handlePeriodNotOpen(
            BillingPeriodNotOpenForInvoiceException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "billing.period_not_open", ex.getMessage(), request);
    }

    @ExceptionHandler({
        InvalidTariffException.class,
        TariffNotEffectiveException.class,
        InvalidRebillReferenceException.class
    })
    ResponseEntity<ProblemDetail> handleTariff(RuntimeException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNPROCESSABLE_ENTITY, "billing.tariff_invalid", ex.getMessage(), request);
    }
}