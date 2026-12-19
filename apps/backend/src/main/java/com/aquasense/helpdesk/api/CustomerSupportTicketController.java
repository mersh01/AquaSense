package com.aquasense.helpdesk.api;

import com.aquasense.helpdesk.application.SupportTicketCustomerService;
import com.aquasense.helpdesk.application.TicketConversationService;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/support/tickets")
public class CustomerSupportTicketController {

    private static final int MAX_PAGE_SIZE = 50;

    private final SupportTicketCustomerService supportTicketCustomerService;
    private final TicketConversationService conversation;

    public CustomerSupportTicketController(
            SupportTicketCustomerService supportTicketCustomerService, TicketConversationService conversation) {
        this.supportTicketCustomerService = supportTicketCustomerService;
        this.conversation = conversation;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.self.read\")")
    SupportTicketController.PagedSupportTicketsResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<SupportTicketEntity> result = supportTicketCustomerService.list(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return SupportTicketController.PagedSupportTicketsResponse.from(result);
    }

    @GetMapping("/{ticketId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.self.read\")")
    SupportTicketController.SupportTicketResponse get(@PathVariable UUID ticketId) {
        return SupportTicketController.SupportTicketResponse.from(supportTicketCustomerService.get(ticketId));
    }

    @GetMapping("/{ticketId}/messages")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.self.read')")
    TicketConversationService.MessagePage messages(
            @PathVariable UUID ticketId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return conversation.customerHistory(ticketId, page, size);
    }

    @PostMapping(value = "/{ticketId}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.self.read')"
            + " and @permissionAuthorizer.hasTenantPermission('support.ticket.self.create')")
    TicketConversationService.Message reply(
            @PathVariable UUID ticketId, @Valid @ModelAttribute SupportTicketController.PublicReply request) {
        return conversation.customerReply(ticketId, request.operationId(), request.body(), request.photo());
    }

    @GetMapping("/{ticketId}/messages/{messageId}/photo")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('support.ticket.self.read')")
    ResponseEntity<Resource> photo(@PathVariable UUID ticketId, @PathVariable UUID messageId) {
        return SupportTicketController.photoResponse(conversation.customerPhoto(ticketId, messageId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"support.ticket.self.create\")")
    SupportTicketController.SupportTicketResponse create(@Valid @RequestBody CreateCustomerTicketRequest request) {
        return SupportTicketController.SupportTicketResponse.from(supportTicketCustomerService.create(
                request.serviceConnectionId(),
                request.category(),
                request.subject(),
                request.description(),
                request.priority()));
    }

    public record CreateCustomerTicketRequest(
            @NotNull UUID serviceConnectionId,
            @NotBlank String category,
            @NotBlank String subject,
            @NotBlank String description,
            @NotBlank String priority) {}
}