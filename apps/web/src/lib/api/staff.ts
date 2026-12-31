import { tenantRequest } from "./http";

export type StaffInvitation = {
  id: string;
  inviteeName: string;
  phoneE164: string;
  organizationUnitId: string;
  roleId: string;
  accessScope: string;
  status: string;
  expiresAt: string;
  acceptedAt: string | null;
};

export type CreatedStaffInvitation = {
  id: string;
  inviteUrl: string;
  expiresAt: string;
};

export type ConnectionApplication = {
  id: string;
  userId: string;
  phoneE164: string;
  serviceAddress: string | null;
  notes: string | null;
  status: string;
  reviewedBy: string | null;
  reviewedAt: string | null;
  createdAt: string;
};

export function listStaffInvitations(tenantId: string) {
  return tenantRequest<StaffInvitation[]>(tenantId, "staff-invitations");
}

export function createStaffInvitation(
  tenantId: string,
  body: {
    inviteeName: string;
    phone: string;
    organizationUnitId: string;
    roleId: string;
    accessScope: string;
  },
) {
  return tenantRequest<CreatedStaffInvitation>(tenantId, "staff-invitations", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function resendStaffInvitation(tenantId: string, invitationId: string) {
  return tenantRequest<CreatedStaffInvitation>(tenantId, `staff-invitations/${invitationId}/resend`, {
    method: "POST",
  });
}

export function revokeStaffInvitation(tenantId: string, invitationId: string) {
  return tenantRequest<void>(tenantId, `staff-invitations/${invitationId}/revoke`, { method: "POST" });
}

export function listConnectionApplications(tenantId: string, status?: string) {
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  return tenantRequest<ConnectionApplication[]>(tenantId, `connection-registration-applications${query}`);
}

export function approveConnectionApplication(tenantId: string, applicationId: string, customerId: string) {
  return tenantRequest<ConnectionApplication>(
    tenantId,
    `connection-registration-applications/${applicationId}/approve`,
    { method: "POST", body: JSON.stringify({ customerId }) },
  );
}

export function rejectConnectionApplication(tenantId: string, applicationId: string) {
  return tenantRequest<ConnectionApplication>(
    tenantId,
    `connection-registration-applications/${applicationId}/reject`,
    { method: "POST" },
  );
}
