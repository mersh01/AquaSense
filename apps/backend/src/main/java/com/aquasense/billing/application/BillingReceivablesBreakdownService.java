package com.aquasense.billing.application;

import com.aquasense.billing.api.BillingReceivablesQueryApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BillingReceivablesBreakdownService {

    private final BillingReceivablesQueryService billingReceivablesQueryService;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final BillingReceivablesOrgScopeService billingReceivablesOrgScopeService;

    public BillingReceivablesBreakdownService(
            BillingReceivablesQueryService billingReceivablesQueryService,
            OrganizationHierarchyApi organizationHierarchyApi,
            BillingReceivablesOrgScopeService billingReceivablesOrgScopeService) {
        this.billingReceivablesQueryService = billingReceivablesQueryService;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.billingReceivablesOrgScopeService = billingReceivablesOrgScopeService;
    }

    @Transactional(readOnly = true)
    public BillingReceivablesQueryApi.OrganizationAgingBreakdown breakdown(
            UUID parentOrganizationUnitId, UUID customerId, LocalDate asOfDate) {
        UUID tenantId = TenantContext.requireTenantId();
        billingReceivablesOrgScopeService.resolveScope(parentOrganizationUnitId);

        List<BillingReceivablesQueryApi.OrganizationAgingRow> rows = new ArrayList<>();
        rows.add(summarizeForUnit(tenantId, parentOrganizationUnitId, customerId, asOfDate));

        for (UUID childUnitId : organizationHierarchyApi.listChildUnitIds(tenantId, parentOrganizationUnitId)) {
            rows.add(summarizeForUnit(tenantId, childUnitId, customerId, asOfDate));
        }

        return new BillingReceivablesQueryApi.OrganizationAgingBreakdown(parentOrganizationUnitId, rows);
    }

    private BillingReceivablesQueryApi.OrganizationAgingRow summarizeForUnit(
            UUID tenantId, UUID organizationUnitId, UUID customerId, LocalDate asOfDate) {
        BillingReceivablesOrgScopeService.OrgReceivablesScope scope =
                billingReceivablesOrgScopeService.resolveScope(organizationUnitId);
        BillingReceivablesQueryApi.ReceivablesAgingReport report =
                billingReceivablesQueryService.summarizeAgingForScope(tenantId, customerId, scope, asOfDate);
        return new BillingReceivablesQueryApi.OrganizationAgingRow(organizationUnitId, report);
    }
}