"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { TranslationAdmin } from "@/features/translations/translation-admin";
import { Permission } from "@/lib/permissions";

export default function TranslationsAdminPage() {
  return (
    <div className="space-y-5">
      <PageHeader
        title="Translations"
        description="Add languages, edit tenant text, import or export UTF-8 files, and publish drafts."
      />
      <TenantAccess permission={Permission.translationManage}>
        {(tenantId) => <TranslationAdmin tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
