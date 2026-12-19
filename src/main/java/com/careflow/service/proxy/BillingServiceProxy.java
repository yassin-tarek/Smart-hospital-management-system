package com.careflow.service.proxy;

import com.careflow.model.Invoice;
import com.careflow.model.InvoiceSummaryView;
import com.careflow.model.Payment;
import com.careflow.model.ServiceItem;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.model.enums.Permission;
import com.careflow.service.AccessControl;
import com.careflow.service.BillingService;

import java.util.List;

/**
 * Proxy pattern: enforces BILLING_MANAGE permission before delegating to BillingService.
 */
public class BillingServiceProxy implements BillingService {

    private final BillingService delegate;
    private final AccessControl access;

    public BillingServiceProxy(BillingService delegate, AccessControl access) {
        this.delegate = delegate;
        this.access = access;
    }

    @Override
    public Invoice createInvoice(int patientId, Integer appointmentId,
                                 List<ServiceItem> services, long consultationFeePiasters,
                                 long discountPiasters) {
        access.require(Permission.BILLING_MANAGE);
        return delegate.createInvoice(patientId, appointmentId, services,
                consultationFeePiasters, discountPiasters);
    }

    @Override
    public void applyDiscount(int invoiceId, long discountPiasters) {
        access.require(Permission.BILLING_MANAGE);
        delegate.applyDiscount(invoiceId, discountPiasters);
    }

    @Override
    public Payment recordPayment(int invoiceId, long amountPiasters,
                                 PaymentMethod method, String requestToken) {
        access.require(Permission.BILLING_MANAGE);
        return delegate.recordPayment(invoiceId, amountPiasters, method, requestToken);
    }

    @Override
    public Invoice details(int invoiceId) {
        access.require(Permission.BILLING_MANAGE);
        return delegate.details(invoiceId);
    }

    @Override
    public List<InvoiceSummaryView> allInvoices() {
        access.require(Permission.BILLING_MANAGE);
        return delegate.allInvoices();
    }

    @Override
    public List<InvoiceSummaryView> outstanding() {
        access.require(Permission.BILLING_MANAGE);
        return delegate.outstanding();
    }

    @Override
    public List<ServiceItem> serviceItems() {
        access.require(Permission.BILLING_MANAGE);
        return delegate.serviceItems();
    }

    @Override
    public ServiceItem addServiceItem(ServiceItem item) {
        access.require(Permission.BILLING_MANAGE);
        return delegate.addServiceItem(item);
    }
}
