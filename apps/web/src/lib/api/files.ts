import { tenantFetch } from "./http";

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
  const response = await tenantFetch(tenantId, "files", {
    method: "POST",
    body: form,
  });
  if (!response.ok) {
    throw new Error(`File upload failed (${response.status})`);
  }
  return response.json() as Promise<UploadedFile>;
}