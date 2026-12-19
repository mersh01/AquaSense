package com.aquasense.helpdesk.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.file.api.TicketPhotoApi;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketMessageEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketMessageRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TicketConversationService {

    private final SupportTicketCustomerService customerTickets;
    private final SupportTicketManagementService tickets;
    private final SupportAccessContext access;
    private final AuthorizationApi authorization;
    private final SupportTicketMessageRepository messages;
    private final TicketPhotoApi photos;

    public TicketConversationService(
            SupportTicketCustomerService customerTickets,
            SupportTicketManagementService tickets,
            SupportAccessContext access,
            AuthorizationApi authorization,
            SupportTicketMessageRepository messages,
            TicketPhotoApi photos) {
        this.customerTickets = customerTickets;
        this.tickets = tickets;
        this.access = access;
        this.authorization = authorization;
        this.messages = messages;
        this.photos = photos;
    }

    public MessagePage customerHistory(UUID ticketId, int page, int size) {
        return history(customerTickets.get(ticketId), page, size);
    }

    public MessagePage staffHistory(UUID ticketId, int page, int size) {
        return history(requireStaffRead(ticketId), page, size);
    }

    public TicketPhotoApi.Photo customerPhoto(UUID ticketId, UUID messageId) {
        return photo(customerTickets.get(ticketId), messageId);
    }

    public TicketPhotoApi.Photo staffPhoto(UUID ticketId, UUID messageId) {
        return photo(requireStaffRead(ticketId), messageId);
    }

    @Transactional
    public Message customerReply(UUID ticketId, UUID operationId, String body, MultipartFile photo) {
        return append(customerTickets.lockForReply(ticketId), "CUSTOMER", operationId, body.strip(), photo);
    }

    @Transactional
    public Message staffReply(UUID ticketId, UUID operationId, String body, MultipartFile photo) {
        SupportTicketEntity ticket = tickets.getForManage(ticketId);
        requireScope(ticket, "support.ticket.manage");
        return append(ticket, "STAFF", operationId, body.strip(), photo);
    }

    private SupportTicketEntity requireStaffRead(UUID ticketId) {
        SupportTicketEntity ticket = tickets.get(ticketId);
        requireScope(ticket, "support.ticket.read");
        return ticket;
    }

    private void requireScope(SupportTicketEntity ticket, String permission) {
        UUID tenantId = ticket.getTenantId();
        if (!authorization.userHasPermissionForOrganizationUnit(
                access.requireUserId(tenantId), tenantId, permission, ticket.getOrganizationUnitId())) {
            throw new SupportTicketAccessDeniedException();
        }
    }

    private MessagePage history(SupportTicketEntity ticket, int page, int size) {
        if (page < 0) {
            throw new InvalidSupportTicketTargetException("Page must be non-negative");
        }
        var result = messages.findByTenantIdAndTicketIdOrderByCreatedAtDescIdDesc(
                ticket.getTenantId(), ticket.getId(), PageRequest.of(page, Math.clamp(size, 1, 50)));
        return new MessagePage(result.map(Message::from).getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    private TicketPhotoApi.Photo photo(SupportTicketEntity ticket, UUID messageId) {
        UUID photoId = messages.findByTenantIdAndTicketIdAndId(ticket.getTenantId(), ticket.getId(), messageId)
                .map(SupportTicketMessageEntity::getPhotoId)
                .orElseThrow(TicketPhotoNotFoundException::new);
        return photos.open(photoId);
    }

    // Both reply paths lock the same ticket as lifecycle updates before checking retries or uploading.
    private Message append(
            SupportTicketEntity ticket, String authorType, UUID operationId, String body, MultipartFile photo) {
        MultipartFile image = photo != null && !photo.isEmpty() ? photo : null;
        UUID tenantId = ticket.getTenantId();
        UUID actor = access.requireUserId(tenantId);
        var previous = messages.findByTenantIdAndTicketIdAndAuthorIdAndOperationId(
                tenantId, ticket.getId(), actor, operationId);
        if (previous.isPresent()) {
            var saved = previous.get();
            UUID photoId = saved.getPhotoId();
            if (!saved.getAuthorType().equals(authorType) || !saved.getBody().equals(body)
                    || (photoId == null) != (image == null) || (photoId != null && !photos.matches(photoId, image))) {
                throw new TicketMessageConflictException("Operation ID already used for another message");
            }
            return Message.from(saved);
        }
        if (!SupportTicketEntity.STATUS_OPEN.equals(ticket.getStatus())
                && !SupportTicketEntity.STATUS_IN_PROGRESS.equals(ticket.getStatus())) {
            throw new TicketMessageConflictException("This ticket is no longer open for replies");
        }
        UUID photoId = image == null ? null : photos.upload(image);
        if ("STAFF".equals(authorType)) {
            tickets.markFirstResponseIfNeeded(ticket);
        }
        ticket.markConversationUpdated();
        return Message.from(messages.save(
                new SupportTicketMessageEntity(ticket, actor, authorType, operationId, body, photoId)));
    }

    public record Message(UUID id, String authorType, String body, boolean hasPhoto, Instant createdAt) {
        static Message from(SupportTicketMessageEntity message) {
            return new Message(message.getId(), message.getAuthorType(), message.getBody(),
                    message.getPhotoId() != null, message.getCreatedAt());
        }
    }

    public record MessagePage(List<Message> content, int page, int size, long totalElements, int totalPages) {}
}
