package com.aquasense.fieldwork.api;

import com.aquasense.fieldwork.application.FieldReviewService;
import com.aquasense.inventory.api.FieldStockApi;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class FieldReviewController {
    private static final String FIELD = "@permissionAuthorizer.hasTenantPermission('maintenance.workorder.field')"
            + " and @permissionAuthorizer.hasTenantPermission('maintenance.workorder.read')";
    private static final String CUSTOMER = "@permissionAuthorizer.hasTenantPermission('portal.request.self.read')";
    private static final String MANAGER = "@permissionAuthorizer.hasTenantPermission('maintenance.workorder.manage')";
    private static final String ERP = "/maintenance/work-orders/{orderId}/field-review";
    private final FieldReviewService service;

    public FieldReviewController(FieldReviewService service) {
        this.service = service;
    }

    @GetMapping("/me/field-work/{orderId}/meters")
    @PreAuthorize(FIELD)
    @Operation(summary = "Search available serialized meters for an assigned job")
    public List<FieldStockApi.Meter> meters(@PathVariable UUID orderId, @RequestParam(defaultValue = "") String q) {
        return service.available(orderId, q);
    }

    @GetMapping("/me/field-work/{orderId}")
    @PreAuthorize(FIELD)
    @Operation(summary = "Read the latest submission for the current assignee")
    public FieldReviewView status(@PathVariable UUID orderId) {
        return service.technician(orderId);
    }

    @PostMapping("/me/field-work/{orderId}/submit")
    @PreAuthorize(FIELD)
    @Operation(summary = "Submit versioned work for customer review or record an assigned manual reading")
    public FieldReviewView submit(@PathVariable UUID orderId, @Valid @RequestBody FieldSubmission submission) {
        return service.submit(orderId, submission);
    }

    @GetMapping("/me/portal/work-reviews")
    @PreAuthorize(CUSTOMER)
    @Operation(summary = "List review history for the linked customer's current connections")
    public ReviewPage mine(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var result = service.mine(page, size);
        return new ReviewPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages());
    }

    @PostMapping("/me/portal/work-reviews/{id}/decision")
    @PreAuthorize(CUSTOMER + " and @permissionAuthorizer.hasTenantPermission('portal.request.self.create')")
    @Operation(summary = "Accept or reject the exact evidence revision; does not activate a meter")
    public FieldReviewView decide(@PathVariable UUID id, @Valid @RequestBody Decision body) {
        return service.decide(id, body.approve(), body.reason());
    }

    @GetMapping("/me/portal/work-reviews/{id}/photos/{index}")
    @PreAuthorize(CUSTOMER)
    @Operation(summary = "Read a customer-visible evidence photo")
    public ResponseEntity<Resource> customerPhoto(@PathVariable UUID id, @PathVariable int index) {
        return evidence(service.customerPhoto(id, index));
    }

    @GetMapping(ERP)
    @PreAuthorize(MANAGER)
    @Operation(summary = "Read the latest submission in an authorized work-order scope")
    public FieldReviewView managed(@PathVariable UUID orderId) {
        return service.manager(orderId);
    }

    @GetMapping(ERP + "/{id}/photos/{index}")
    @PreAuthorize(MANAGER)
    @Operation(summary = "Read scoped field evidence for processing")
    public ResponseEntity<Resource> managerPhoto(@PathVariable UUID orderId, @PathVariable UUID id,
                                                  @PathVariable int index) {
        return evidence(service.managerPhoto(orderId, id, index));
    }

    @PostMapping(ERP + "/{id}/process")
    @PreAuthorize(MANAGER)
    @Operation(summary = "Revalidate and process an approved submission in one transaction")
    public FieldReviewView process(@PathVariable UUID orderId, @PathVariable UUID id) {
        return service.process(orderId, id);
    }

    private ResponseEntity<Resource> evidence(Resource photo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-Content-Type-Options", "nosniff").body(photo);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail failure(ResponseStatusException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(ex.getStatusCode());
        String detail = ex.getReason() != null ? ex.getReason() : problem.getTitle();
        problem.setDetail(detail);
        return com.aquasense.shared.exception.ApiProblems.enrich(problem, "FIELD_REVIEW_ERROR", java.util.Map.of());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail invalid() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setDetail("Malformed field review request");
        return com.aquasense.shared.exception.ApiProblems.enrich(
                problem, "MALFORMED_FIELD_REVIEW_REQUEST", java.util.Map.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail conflict() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setDetail("Field review conflict");
        return com.aquasense.shared.exception.ApiProblems.enrich(problem, "FIELD_REVIEW_CONFLICT", java.util.Map.of());
    }

    public record Decision(@NotNull Boolean approve, @Size(max = 1000) String reason) {}
    public record ReviewPage(List<FieldReviewView> content, int page, int size, long totalElements, int totalPages) {}
}
