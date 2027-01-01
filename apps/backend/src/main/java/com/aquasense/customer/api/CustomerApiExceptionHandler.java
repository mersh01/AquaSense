package com.aquasense.customer.api;

import com.aquasense.customer.application.InvalidCustomerImportException;
import com.aquasense.shared.exception.ApiProblems;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(basePackageClasses = CustomerController.class)
public class CustomerApiExceptionHandler {

    @ExceptionHandler(InvalidCustomerImportException.class)
    ResponseEntity<ProblemDetail> handleInvalidImport(InvalidCustomerImportException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid customer import");
        problem.setDetail(ex.getMessage());
        ApiProblems.enrich(problem, "INVALID_CUSTOMER_IMPORT", Map.of());
        return ResponseEntity.badRequest().body(problem);
    }
}