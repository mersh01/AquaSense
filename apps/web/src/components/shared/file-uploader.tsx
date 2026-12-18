"use client";

import { uploadTenantFile, type UploadedFile } from "@/lib/api/files";
import { cn } from "@/lib/utils";
import { CheckCircle2, Upload } from "lucide-react";
import { useState } from "react";

export type FileUploaderProps = {
  tenantId: string;
  accept?: string;
  label?: string;
  onUploaded: (file: UploadedFile) => void;
  onError?: (message: string) => void;
  className?: string;
};

export function FileUploader({
  tenantId,
  accept = "image/*,.pdf",
  label = "Upload evidence file",
  onUploaded,
  onError,
  className,
}: FileUploaderProps) {
  const [uploading, setUploading] = useState(false);
  const [lastUploaded, setLastUploaded] = useState<UploadedFile | null>(null);

  async function handleFile(file: File | undefined) {
    if (!file) return;
    setUploading(true);
    try {
      const uploaded = await uploadTenantFile(tenantId, file);
      setLastUploaded(uploaded);
      onUploaded(uploaded);
    } catch (err) {
      const message = err instanceof Error ? err.message : "File upload failed";
      onError?.(message);
    } finally {
      setUploading(false);
    }
  }

  return (
    <label
      className={cn(
        "flex cursor-pointer flex-col items-center justify-center rounded-md border border-dashed border-slate-300 bg-slate-50/70 px-4 py-3 text-center transition hover:border-sky-400 hover:bg-sky-50/30",
        uploading && "pointer-events-none opacity-60",
        className,
      )}
    >
      <input
        type="file"
        accept={accept}
        className="hidden"
        onChange={(e) => void handleFile(e.target.files?.[0])}
      />
      <div className="flex items-center gap-2 text-xs font-medium text-slate-700">
        {lastUploaded ? (
          <>
            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
            <span>{lastUploaded.originalFilename}</span>
          </>
        ) : (
          <>
            <Upload className="h-4 w-4 text-slate-500" />
            <span>{uploading ? "Uploading..." : label}</span>
          </>
        )}
      </div>
      {lastUploaded ? (
        <span className="mt-1 max-w-full truncate font-mono text-[11px] text-emerald-700">
          {lastUploaded.storageUri}
        </span>
      ) : null}
    </label>
  );
}
