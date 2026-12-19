import { tenantRequest } from "./http";

export type OrganizationLevel = {
  id: string;
  name: string;
  code: string;
  depth: number;
};

export type OrganizationUnit = {
  id: string;
  levelId: string;
  parentId: string | null;
  name: string;
  code: string;
  description: string | null;
  status: string;
};

export async function listOrganizationLevels(
  tenantId: string,
): Promise<OrganizationLevel[]> {
  return tenantRequest(tenantId, "organization-levels");
}

export async function listOrganizationUnits(
  tenantId: string,
): Promise<OrganizationUnit[]> {
  return tenantRequest(tenantId, "organization-units");
}

export type CreateOrganizationLevelInput = {
  name: string;
  code: string;
  depth: number;
  allowedParentLevelIds?: string[];
};

export async function createOrganizationLevel(
  tenantId: string,
  input: CreateOrganizationLevelInput,
): Promise<OrganizationLevel> {
  return tenantRequest(tenantId, "organization-levels", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export type CreateOrganizationUnitInput = {
  levelId: string;
  parentId?: string | null;
  name: string;
  code: string;
  description?: string;
};

export async function createOrganizationUnit(
  tenantId: string,
  input: CreateOrganizationUnitInput,
): Promise<OrganizationUnit> {
  return tenantRequest(tenantId, "organization-units", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function moveOrganizationUnit(tenantId: string, id: string, newParentId: string) {
  return tenantRequest<OrganizationUnit>(tenantId, `organization-units/${encodeURIComponent(id)}/move`, {
    method: "POST",
    body: JSON.stringify({ newParentId }),
  });
}

export function updateOrganizationUnit(tenantId: string, id: string,
  changes: Pick<OrganizationUnit, "name" | "description" | "status">) {
  return tenantRequest<OrganizationUnit>(tenantId, `organization-units/${encodeURIComponent(id)}`, {
    method: "PATCH",
    body: JSON.stringify(changes),
  });
}