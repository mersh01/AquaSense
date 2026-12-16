const TENANT_HEADER = "x-tenant-id";

export type UploadedFile = {
  id: string;
  storageUri: string;
  originalFilename: string;
  contentType: string;
  sizeBytes: number;
};

export async function uploadTenantFile(tenantId: string, file: File): Promise<UploadedFile> {
  const form = new FormData();
  form.append("file", file);
  const response = await fetch("/api/backend/files", {
    method: "POST",
    headers: { [TENANT_HEADER]: tenantId },
    body: form,
    cache: "no-store",
  });
  if (!response.ok) {
    throw new Error(`File upload failed (${response.status})`);
  }
  return response.json() as Promise<UploadedFile>;
}