package com.aquasense.billing.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BillingReceivablesOrgScopeService {

    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator organizationUnitAccessEvaluator;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final BillingAccessContext billingAccessContext;

    public BillingReceivablesOrgScopeService(
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator organizationUnitAccessEvaluator,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            BillingAccessContext billingAccessContext) {
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.organizationUnitAccessEvaluator = organizationUnitAccessEvaluator;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.billingAccessContext = billingAccessContext;
    }

    @Transactional(readOnly = true)
    public OrgReceivablesScope resolveScope(UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        if (organizationUnitId == null) {
            return OrgReceivablesScope.tenantWide();
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new IllegalArgumentException("Organization unit not found in tenant: " + organizationUnitId);
        }
        UUID userId = billingAccessContext.requireUserId(tenantId);
        organizationUnitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
        List<UUID> unitIds = organizationHierarchyApi.collectSelfAndDescendantUnitIds(tenantId, organizationUnitId);
        Set<UUID> connectionIds =
                serviceConnectionQueryApi.findConnectionIdsInOrganizationUnits(tenantId, unitIds);
        Set<UUID> customerIds =
                serviceConnectionQueryApi.findCustomerIdsInOrganizationUnits(tenantId, unitIds);
        return new OrgReceivablesScope(organizationUnitId, connectionIds, customerIds);
    }

    public record OrgReceivablesScope(UUID organizationUnitId, Set<UUID> serviceConnectionIds, Set<UUID> customerIds) {

        public static OrgReceivablesScope tenantWide() {
            return new OrgReceivablesScope(null, null, null);
        }

        public boolean isTenantWide() {
            return organizationUnitId == null;
        }
    }
}