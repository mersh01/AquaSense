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

const TENANT_HEADER = "x-tenant-id";

async function tenantFetch(
  tenantId: string,
  path: string,
  init?: RequestInit,
): Promise<Response> {
  const headers = new Headers(init?.headers);
  headers.set(TENANT_HEADER, tenantId);
  return fetch(`/api/backend/${path}`, {
    ...init,
    headers,
    cache: "no-store",
  });
}

export async function listOrganizationLevels(
  tenantId: string,
): Promise<OrganizationLevel[]> {
  const response = await tenantFetch(tenantId, "organization-levels");
  if (!response.ok) {
    throw new Error(`Failed to load organization levels (${response.status})`);
  }
  return response.json() as Promise<OrganizationLevel[]>;
}

export async function listOrganizationUnits(
  tenantId: string,
): Promise<OrganizationUnit[]> {
  const response = await tenantFetch(tenantId, "organization-units");
  if (!response.ok) {
    throw new Error(`Failed to load organization units (${response.status})`);
  }
  return response.json() as Promise<OrganizationUnit[]>;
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
  const response = await tenantFetch(tenantId, "organization-levels", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to create organization level (${response.status})`);
  }
  return response.json() as Promise<OrganizationLevel>;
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
  const response = await tenantFetch(tenantId, "organization-units", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to create organization unit (${response.status})`);
  }
  return response.json() as Promise<OrganizationUnit>;
}