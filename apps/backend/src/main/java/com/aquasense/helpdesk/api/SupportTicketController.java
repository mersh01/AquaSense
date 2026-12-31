package com.aquasense.helpdesk.api;

import com.aquasense.file.api.TicketPhotoApi;
import com.aquasense.helpdesk.application.SupportTicketLinkService;
import com.aquasense.helpdesk.application.SupportTicketManagementService;
import com.aquasense.helpdesk.application.TicketConversationService;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketStatusHistoryEntity;
import com.aquasense.identity.api.IdentityUserQueryApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/support/tickets")
public class SupportTicketController {

    private static final int MAX_PAGE_SIZE = 100;

    private final SupportTicketManagementService supportTicketManagementService;
    private final SupportTicketLinkService supportTicketLinkService;
    private final TicketConversationService conversation;
    private final IdentityUserQueryApi identityUserQueryApi;

    public SupportTicketController(
            SupportTicketManagementService supportTicketManagementService,
            SupportTicketLinkService supportTicketLinkService,
            TicketConversationService conversation,
            IdentityUserQueryApi identityUserQueryApi) {
        this.supportTicketManagementService = supportTicketManagementService;
        this.supportTicketLinkService = supportTicketLinkService;
        this.conversation = conversation;
        this.identityUserQueryApi = identityUserQueryApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.read\")")
    PagedSupportTicketsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID organizationUnitId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<SupportTicketEntity> result = supportTicketManagementService.search(
                status,
                customerId,
                organizationUnitId,
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return labeledPage(result);
    }

    @GetMapping("/sla/overdue")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.read\")")
    List<SupportTicketResponse> listSlaOverdue(
            @RequestParam(required = false) UUID organizationUnitId) {
        List<SupportTicketEntity> tickets = supportTicketManagementService.listSlaOverdue(organizationUnitId);
        Map<UUID, String> names = assigneeNames(tickets);
        return tickets.stream().map(ticket -> SupportTicketResponse.from(ticket, names)).toList();
    }

    @GetMapping("/{ticketId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.read\")")
    SupportTicketResponse get(@PathVariable UUID ticketId) {
        return labeled(supportTicketManagementService.get(ticketId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.create\")")
    SupportTicketResponse create(@Valid @RequestBody CreateSupportTicketRequest request) {
        return labeled(supportTicketManagementService.create(
                request.customerId(),
                request.serviceConnectionId(),
                request.organizationUnitId(),
                request.category(),
                request.subject(),
                request.description(),
                request.priority()));
    }

    @GetMapping("/{ticketId}/messages")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.read')")
    TicketConversationService.MessagePage messages(
            @PathVariable UUID ticketId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return conversation.staffHistory(ticketId, page, size);
    }

    @PostMapping(value = "/{ticketId}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.manage')")
    TicketConversationService.Message reply(
            @PathVariable UUID ticketId, @Valid @ModelAttribute PublicReply request) {
        return conversation.staffReply(ticketId, request.operationId(), request.body(), request.photo());
    }

    @GetMapping("/{ticketId}/messages/{messageId}/photo")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.read')")
    ResponseEntity<Resource> photo(@PathVariable UUID ticketId, @PathVariable UUID messageId) {
        return photoResponse(conversation.staffPhoto(ticketId, messageId));
    }

    static ResponseEntity<Resource> photoResponse(TicketPhotoApi.Photo photo) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }

    public record PublicReply(
            @NotNull UUID operationId, @NotBlank @Size(max = 2000) String body, MultipartFile photo) {}

    @GetMapping("/{ticketId}/status-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.read\")")
    List<StatusHistoryResponse> statusHistory(@PathVariable UUID ticketId) {
        return supportTicketManagementService.statusHistory(ticketId).stream()
                .map(StatusHistoryResponse::from)
                .toList();
    }

    @PatchMapping("/{ticketId}/assignment")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.manage\")")
    SupportTicketResponse assign(
            @PathVariable UUID ticketId, @Valid @RequestBody AssignSupportTicketRequest request) {
        return labeled(supportTicketManagementService.assign(ticketId, request.assignedTo()));
    }

    @PatchMapping("/{ticketId}/status")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.manage\")")
    SupportTicketResponse updateStatus(
            @PathVariable UUID ticketId, @Valid @RequestBody UpdateSupportTicketStatusRequest request) {
        return labeled(supportTicketManagementService.updateStatus(
                ticketId, request.status(), request.notes()));
    }

    @PatchMapping("/{ticketId}/priority")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.manage\")")
    SupportTicketResponse escalatePriority(
            @PathVariable UUID ticketId, @Valid @RequestBody EscalateSupportTicketPriorityRequest request) {
        return labeled(supportTicketManagementService.escalatePriority(
                ticketId, request.priority(), request.notes()));
    }

    private SupportTicketResponse labeled(SupportTicketEntity ticket) {
        return SupportTicketResponse.from(ticket, assigneeNames(List.of(ticket)));
    }

    private PagedSupportTicketsResponse labeledPage(Page<SupportTicketEntity> page) {
        Map<UUID, String> names = assigneeNames(page.getContent());
        return new PagedSupportTicketsResponse(
                page.getContent().stream().map(ticket -> SupportTicketResponse.from(ticket, names)).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private Map<UUID, String> assigneeNames(Collection<SupportTicketEntity> tickets) {
        List<UUID> ids = tickets.stream()
                .map(SupportTicketEntity::getAssignedTo)
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return identityUserQueryApi.summarizeUsers(ids).stream()
                .collect(Collectors.toMap(
                        IdentityUserQueryApi.UserSummary::id,
                        user -> user.fullName() == null || user.fullName().isBlank() ? user.email() : user.fullName(),
                        (a, b) -> a));
    }

    @GetMapping("/{ticketId}/links")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.read\")")
    List<TicketLinkResponse> listLinks(@PathVariable UUID ticketId) {
        return supportTicketLinkService.listLinks(ticketId).stream()
                .map(TicketLinkResponse::from)
                .toList();
    }

    @PostMapping("/{ticketId}/links")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.manage\")")
    TicketLinkResponse addLink(
            @PathVariable UUID ticketId, @Valid @RequestBody CreateTicketLinkRequest request) {
        return TicketLinkResponse.from(supportTicketLinkService.addLink(
                ticketId, request.linkType(), request.linkedEntityId()));
    }

    @DeleteMapping("/{ticketId}/links/{linkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.manage\")")
    void removeLink(@PathVariable UUID ticketId, @PathVariable UUID linkId) {
        supportTicketLinkService.removeLink(ticketId, linkId);
    }

    public record CreateTicketLinkRequest(@NotBlank String linkType, @NotNull UUID linkedEntityId) {}

    public record TicketLinkResponse(
            UUID id,
            String linkType,
            UUID linkedEntityId,
            boolean targetAccessible,
            String displayLabel,
            UUID createdBy,
            Instant createdAt) {

        static TicketLinkResponse from(SupportTicketLinkService.SupportTicketLinkView view) {
            return new TicketLinkResponse(
                    view.id(),
                    view.linkType(),
                    view.linkedEntityId(),
                    view.targetAccessible(),
                    view.displayLabel(),
                    view.createdBy(),
                    view.createdAt());
        }
    }

    public record AssignSupportTicketRequest(@NotNull UUID assignedTo) {}

    public record UpdateSupportTicketStatusRequest(@NotBlank String status, String notes) {}

    public record EscalateSupportTicketPriorityRequest(@NotBlank String priority, String notes) {}

    public record StatusHistoryResponse(
            UUID id,
            String fromStatus,
            String toStatus,
            UUID changedBy,
            Instant changedAt,
            String notes) {

        static StatusHistoryResponse from(SupportTicketStatusHistoryEntity entity) {
            return new StatusHistoryResponse(
                    entity.getId(),
                    entity.getFromStatus(),
                    entity.getToStatus(),
                    entity.getChangedBy(),
                    entity.getChangedAt(),
                    entity.getNotes());
        }
    }

    public record CreateSupportTicketRequest(
            @NotNull UUID customerId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            @NotBlank String category,
            @NotBlank String subject,
            @NotBlank String description,
            @NotBlank String priority) {}

    public record SupportTicketResponse(
            UUID id,
            String ticketNumber,
            UUID customerId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            String category,
            String subject,
            String description,
            String priority,
            String status,
            UUID reportedBy,
            UUID assignedTo,
            String assignedToName,
            Instant resolvedAt,
            Instant closedAt,
            Instant firstRespondedAt,
            Instant slaResponseDueAt,
            Instant slaResolutionDueAt,
            Instant createdAt,
            Instant updatedAt) {

        static SupportTicketResponse from(SupportTicketEntity entity) {
            return from(entity, Map.of());
        }

        static SupportTicketResponse from(SupportTicketEntity entity, Map<UUID, String> assigneeNames) {
            return new SupportTicketResponse(
                    entity.getId(),
                    entity.getTicketNumber(),
                    entity.getCustomerId(),
                    entity.getServiceConnectionId(),
                    entity.getOrganizationUnitId(),
                    entity.getCategory(),
                    entity.getSubject(),
                    entity.getDescription(),
                    entity.getPriority(),
                    entity.getStatus(),
                    entity.getReportedBy(),
                    entity.getAssignedTo(),
                    entity.getAssignedTo() == null ? null : assigneeNames.get(entity.getAssignedTo()),
                    entity.getResolvedAt(),
                    entity.getClosedAt(),
                    entity.getFirstRespondedAt(),
                    entity.getSlaResponseDueAt(),
                    entity.getSlaResolutionDueAt(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt());
        }
    }

    public record PagedSupportTicketsResponse(
            List<SupportTicketResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedSupportTicketsResponse from(Page<SupportTicketEntity> page) {
            return new PagedSupportTicketsResponse(
                    page.getContent().stream().map(SupportTicketResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}