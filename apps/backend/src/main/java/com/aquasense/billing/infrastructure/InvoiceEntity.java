package com.aquasense.billing.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "invoices")
public class InvoiceEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "customer_account_id", nullable = false)
    private UUID customerAccountId;

    @Column(name = "service_connection_id", nullable = false)
    private UUID serviceConnectionId;

    @Column(name = "billing_period_id", nullable = false)
    private UUID billingPeriodId;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "tariff_plan_id", nullable = false)
    private UUID tariffPlanId;

    @Column(name = "replaces_invoice_id")
    private UUID replacesInvoiceId;

    @Column(name = "invoice_number", nullable = false, length = 100)
    private String invoiceNumber;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, precision = 20, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 20, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "vat_rate_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal vatRatePercent = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 20, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "paid_amount", nullable = false, precision = 20, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "tariff_code", nullable = false, length = 100)
    private String tariffCode;

    @Column(name = "tariff_name", nullable = false, length = 150)
    private String tariffName;

    @Column(name = "consumption_unit", length = 20)
    private String consumptionUnit;

    @Column(name = "billable_consumption", nullable = false, precision = 20, scale = 6)
    private BigDecimal billableConsumption;

    @Column(name = "unit_price", nullable = false, precision = 20, scale = 6)
    private BigDecimal unitPrice;

    @Column(name = "fixed_charge", nullable = false, precision = 20, scale = 6)
    private BigDecimal fixedCharge;

    @Column(name = "measured_from", nullable = false)
    private Instant measuredFrom;

    @Column(name = "measured_to", nullable = false)
    private Instant measuredTo;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public void setCustomerId(UUID customerId) {
        this.customerId = customerId;
    }

    public UUID getCustomerAccountId() {
        return customerAccountId;
    }

    public void setCustomerAccountId(UUID customerAccountId) {
        this.customerAccountId = customerAccountId;
    }

    public UUID getServiceConnectionId() {
        return serviceConnectionId;
    }

    public void setServiceConnectionId(UUID serviceConnectionId) {
        this.serviceConnectionId = serviceConnectionId;
    }

    public UUID getBillingPeriodId() {
        return billingPeriodId;
    }

    public void setBillingPeriodId(UUID billingPeriodId) {
        this.billingPeriodId = billingPeriodId;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public UUID getTariffPlanId() {
        return tariffPlanId;
    }

    public void setTariffPlanId(UUID tariffPlanId) {
        this.tariffPlanId = tariffPlanId;
    }

    public UUID getReplacesInvoiceId() {
        return replacesInvoiceId;
    }

    public void setReplacesInvoiceId(UUID replacesInvoiceId) {
        this.replacesInvoiceId = replacesInvoiceId;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(LocalDate issueDate) {
        this.issueDate = issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public void setTaxAmount(BigDecimal taxAmount) {
        this.taxAmount = taxAmount;
    }

    public BigDecimal getVatRatePercent() {
        return vatRatePercent;
    }

    public void setVatRatePercent(BigDecimal vatRatePercent) {
        this.vatRatePercent = vatRatePercent;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(BigDecimal paidAmount) {
        this.paidAmount = paidAmount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTariffCode() {
        return tariffCode;
    }

    public void setTariffCode(String tariffCode) {
        this.tariffCode = tariffCode;
    }

    public String getTariffName() {
        return tariffName;
    }

    public void setTariffName(String tariffName) {
        this.tariffName = tariffName;
    }

    public String getConsumptionUnit() {
        return consumptionUnit;
    }

    public void setConsumptionUnit(String consumptionUnit) {
        this.consumptionUnit = consumptionUnit;
    }

    public BigDecimal getBillableConsumption() {
        return billableConsumption;
    }

    public void setBillableConsumption(BigDecimal billableConsumption) {
        this.billableConsumption = billableConsumption;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getFixedCharge() {
        return fixedCharge;
    }

    public void setFixedCharge(BigDecimal fixedCharge) {
        this.fixedCharge = fixedCharge;
    }

    public Instant getMeasuredFrom() {
        return measuredFrom;
    }

    public void setMeasuredFrom(Instant measuredFrom) {
        this.measuredFrom = measuredFrom;
    }

    public Instant getMeasuredTo() {
        return measuredTo;
    }

    public void setMeasuredTo(Instant measuredTo) {
        this.measuredTo = measuredTo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}