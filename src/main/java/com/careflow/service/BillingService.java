package com.careflow.service;

import com.careflow.model.Invoice;
import com.careflow.model.InvoiceSummaryView;
import com.careflow.model.Payment;
import com.careflow.model.ServiceItem;
import com.careflow.model.enums.PaymentMethod;

import java.util.List;

/** Billing contract implemented by BillingServiceImpl and guarded by BillingServiceProxy. */
public interface BillingService {
    Invoice createInvoice(int patientId, Integer appointmentId,
                          List<ServiceItem> services, long consultationFeePiasters,
                          long discountPiasters);
    void applyDiscount(int invoiceId, long discountPiasters);
    Payment recordPayment(int invoiceId, long amountPiasters,
                          PaymentMethod method, String requestToken);
    Invoice details(int invoiceId);
    List<InvoiceSummaryView> allInvoices();
    List<InvoiceSummaryView> outstanding();
    List<ServiceItem> serviceItems();
    ServiceItem addServiceItem(ServiceItem item);
}
