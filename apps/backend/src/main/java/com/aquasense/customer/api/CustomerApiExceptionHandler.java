package com.aquasense.customer.api;

import com.aquasense.customer.application.InvalidCustomerImportException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = CustomerController.class)
public class CustomerApiExceptionHandler {

    @ExceptionHandler(InvalidCustomerImportException.class)
    ResponseEntity<ProblemDetail> handleInvalidImport(InvalidCustomerImportException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid customer import");
        problem.setDetail(ex.getMessage());
        problem.setProperty("code", "INVALID_CUSTOMER_IMPORT");
        return ResponseEntity.badRequest().body(problem);
    }
}