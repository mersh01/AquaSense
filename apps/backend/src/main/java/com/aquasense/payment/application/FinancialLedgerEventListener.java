package com.aquasense.payment.application;

import com.aquasense.shared.events.InvoiceCancelledForLedgerEvent;
import com.aquasense.shared.events.InvoiceIssuedForLedgerEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class FinancialLedgerEventListener {

    private final FinancialLedgerService financialLedgerService;

    public FinancialLedgerEventListener(FinancialLedgerService financialLedgerService) {
        this.financialLedgerService = financialLedgerService;
    }

    @EventListener
    public void onInvoiceIssued(InvoiceIssuedForLedgerEvent event) {
        financialLedgerService.recordInvoiceIssued(event);
    }

    @EventListener
    public void onInvoiceCancelled(InvoiceCancelledForLedgerEvent event) {
        financialLedgerService.recordInvoiceCancelled(event);
    }
}