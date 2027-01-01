package com.aquasense.maintenance.api;

import com.aquasense.maintenance.application.AssignedWorkOrderService;
import com.aquasense.maintenance.application.AssignedWorkOrderService.AssignedPage;
import com.aquasense.maintenance.application.AssignedWorkOrderService.Command;
import com.aquasense.maintenance.application.AssignedWorkOrderService.Detail;
import com.aquasense.shared.exception.ApiProblems;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/work-orders")
@PreAuthorize("@permissionAuthorizer.hasTenantPermission('maintenance.workorder.read')"
        + " and @permissionAuthorizer.hasTenantPermission('maintenance.workorder.field')")
public class AssignedWorkOrderController {

    private final AssignedWorkOrderService service;

    public AssignedWorkOrderController(AssignedWorkOrderService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List the caller's assigned work orders and unfiltered status counts")
    public AssignedPage list(@RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "20") int size,
                             @RequestParam(required = false) String status) {
        return service.list(page, size, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read an assigned work order and its current revision")
    public Detail get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/actions")
    @Operation(summary = "Apply or replay one versioned field action for the current assignee")
    public Detail act(@PathVariable UUID id, @Valid @RequestBody Command command) {
        return service.act(id, command);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail malformedInput() {
        return ApiProblems.enrich(
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed work order request"),
                "MALFORMED_WORK_ORDER_REQUEST",
                java.util.Map.of());
    }
}
