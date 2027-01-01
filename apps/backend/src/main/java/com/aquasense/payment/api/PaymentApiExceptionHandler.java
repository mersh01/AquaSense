package com.aquasense.payment.api;

import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.billing.api.InvoiceNotPayableForPaymentException;
import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.payment.application.DuplicatePaymentReferenceException;
import com.aquasense.payment.application.DuplicatePaymentStatementException;
import com.aquasense.payment.application.PaymentAlreadyReconciledException;
import com.aquasense.payment.application.PaymentNotReconcilableException;
import com.aquasense.payment.application.UnknownPaymentStatementBatchException;
import com.aquasense.payment.application.PaymentUnappliedBalanceException;
import com.aquasense.payment.application.InvalidPaymentAllocationException;
import com.aquasense.payment.application.InvalidPaymentCallbackSignatureException;
import com.aquasense.payment.application.InvalidPaymentRefundAllocationException;
import com.aquasense.payment.application.PaymentNotRefundableException;
import com.aquasense.payment.application.RefundExceedsAvailableException;
import com.aquasense.payment.application.PaymentSandboxCallbackDisabledException;
import com.aquasense.payment.application.PaymentRefundNotPendingException;
import com.aquasense.payment.application.PaymentRefundSelfApprovalException;
import com.aquasense.payment.application.UnknownPaymentRefundException;
import com.aquasense.payment.application.UnknownPaymentTransactionException;
import com.aquasense.shared.exception.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(
        basePackageClasses = {
            PaymentController.class,
            PaymentCallbackController.class,
            PaymentReconciliationController.class
        })
public class PaymentApiExceptionHandler {

    @ExceptionHandler(InvalidPaymentCallbackSignatureException.class)
    ResponseEntity<ProblemDetail> handleInvalidCallbackSignature(
            InvalidPaymentCallbackSignatureException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNAUTHORIZED, "payment.callback.invalid_signature", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentSandboxCallbackDisabledException.class)
    ResponseEntity<ProblemDetail> handleSandboxDisabled(
            PaymentSandboxCallbackDisabledException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "payment.callback.disabled", ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.BAD_REQUEST, "payment.invalid_request", ex.getMessage(), request);
    }

    @ExceptionHandler(UnknownPaymentRefundException.class)
    ResponseEntity<ProblemDetail> handleRefundNotFound(UnknownPaymentRefundException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "payment.refund_not_found", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentRefundSelfApprovalException.class)
    ResponseEntity<ProblemDetail> handleRefundSelfApproval(
            PaymentRefundSelfApprovalException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "payment.refund_self_approval", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentRefundNotPendingException.class)
    ResponseEntity<ProblemDetail> handleRefundNotPending(
            PaymentRefundNotPendingException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "payment.refund_not_pending", ex.getMessage(), request);
    }

    @ExceptionHandler(UnknownPaymentTransactionException.class)
    ResponseEntity<ProblemDetail> handleNotFound(UnknownPaymentTransactionException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "payment.not_found", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicatePaymentStatementException.class)
    ResponseEntity<ProblemDetail> handleDuplicateStatement(
            DuplicatePaymentStatementException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.CONFLICT, "payment.statement_duplicate", ex.getMessage(), request);
    }

    @ExceptionHandler(UnknownPaymentStatementBatchException.class)
    ResponseEntity<ProblemDetail> handleStatementBatchNotFound(
            UnknownPaymentStatementBatchException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.NOT_FOUND, "payment.statement_batch_not_found", ex.getMessage(), request);
    }

    @ExceptionHandler({PaymentAlreadyReconciledException.class, PaymentNotReconcilableException.class})
    ResponseEntity<ProblemDetail> handlePaymentReconcile(RuntimeException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNPROCESSABLE_ENTITY, "payment.reconcile_invalid", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicatePaymentReferenceException.class)
    ResponseEntity<ProblemDetail> handleDuplicate(DuplicatePaymentReferenceException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.CONFLICT, "payment.duplicate_reference", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentNotRefundableException.class)
    ResponseEntity<ProblemDetail> handleNotRefundable(PaymentNotRefundableException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNPROCESSABLE_ENTITY, "payment.not_refundable", ex.getMessage(), request);
    }

    @ExceptionHandler({RefundExceedsAvailableException.class, InvalidPaymentRefundAllocationException.class})
    ResponseEntity<ProblemDetail> handleRefundValidation(RuntimeException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNPROCESSABLE_ENTITY, "payment.refund_invalid", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentUnappliedBalanceException.class)
    ResponseEntity<ProblemDetail> handleUnapplied(PaymentUnappliedBalanceException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.UNPROCESSABLE_ENTITY, "payment.unapplied_insufficient", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidPaymentAllocationException.class)
    ResponseEntity<ProblemDetail> handleInvalidAllocation(
            InvalidPaymentAllocationException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.UNPROCESSABLE_ENTITY, "payment.invalid_allocation", ex.getMessage(), request);
    }

    @ExceptionHandler({
        UnknownInvoiceException.class,
        InvoiceNotPayableForPaymentException.class,
        InvoiceAllocationExceedsBalanceDueException.class
    })
    ResponseEntity<ProblemDetail> handleBillingInvoice(RuntimeException ex, HttpServletRequest request) {
        HttpStatus status = ex instanceof UnknownInvoiceException ? HttpStatus.NOT_FOUND : HttpStatus.UNPROCESSABLE_ENTITY;
        return ApiProblems.entity(status, "payment.invoice_allocation", ex.getMessage(), request);
    }
}
