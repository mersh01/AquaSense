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
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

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
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle(HttpStatus.UNAUTHORIZED.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.callback.invalid_signature"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
    }

    @ExceptionHandler(PaymentSandboxCallbackDisabledException.class)
    ResponseEntity<ProblemDetail> handleSandboxDisabled(
            PaymentSandboxCallbackDisabledException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.callback.disabled"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.invalid_request"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    @ExceptionHandler(UnknownPaymentRefundException.class)
    ResponseEntity<ProblemDetail> handleRefundNotFound(UnknownPaymentRefundException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.refund_not_found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(PaymentRefundSelfApprovalException.class)
    ResponseEntity<ProblemDetail> handleRefundSelfApproval(
            PaymentRefundSelfApprovalException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.refund_self_approval"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(PaymentRefundNotPendingException.class)
    ResponseEntity<ProblemDetail> handleRefundNotPending(
            PaymentRefundNotPendingException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.refund_not_pending"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(UnknownPaymentTransactionException.class)
    ResponseEntity<ProblemDetail> handleNotFound(UnknownPaymentTransactionException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.not_found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(DuplicatePaymentStatementException.class)
    ResponseEntity<ProblemDetail> handleDuplicateStatement(
            DuplicatePaymentStatementException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.statement_duplicate"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler(UnknownPaymentStatementBatchException.class)
    ResponseEntity<ProblemDetail> handleStatementBatchNotFound(
            UnknownPaymentStatementBatchException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.statement_batch_not_found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler({PaymentAlreadyReconciledException.class, PaymentNotReconcilableException.class})
    ResponseEntity<ProblemDetail> handlePaymentReconcile(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.reconcile_invalid"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(DuplicatePaymentReferenceException.class)
    ResponseEntity<ProblemDetail> handleDuplicate(DuplicatePaymentReferenceException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.duplicate_reference"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler(PaymentNotRefundableException.class)
    ResponseEntity<ProblemDetail> handleNotRefundable(PaymentNotRefundableException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.not_refundable"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler({RefundExceedsAvailableException.class, InvalidPaymentRefundAllocationException.class})
    ResponseEntity<ProblemDetail> handleRefundValidation(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.refund_invalid"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(PaymentUnappliedBalanceException.class)
    ResponseEntity<ProblemDetail> handleUnapplied(PaymentUnappliedBalanceException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.unapplied_insufficient"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler(InvalidPaymentAllocationException.class)
    ResponseEntity<ProblemDetail> handleInvalidAllocation(
            InvalidPaymentAllocationException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle(HttpStatus.UNPROCESSABLE_ENTITY.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.invalid_allocation"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
    }

    @ExceptionHandler({
        UnknownInvoiceException.class,
        InvoiceNotPayableForPaymentException.class,
        InvoiceAllocationExceedsBalanceDueException.class
    })
    ResponseEntity<ProblemDetail> handleBillingInvoice(RuntimeException ex, HttpServletRequest request) {
        HttpStatus status = ex instanceof UnknownInvoiceException ? HttpStatus.NOT_FOUND : HttpStatus.UNPROCESSABLE_ENTITY;
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setTitle(status.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/payment.invoice_allocation"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(status).body(problem);
    }
}