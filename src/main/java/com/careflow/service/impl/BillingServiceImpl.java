package com.careflow.service.impl;

import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.PaymentDao;
import com.careflow.dao.ServiceItemDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceBalance;
import com.careflow.model.InvoiceItem;
import com.careflow.model.InvoiceSummaryView;
import com.careflow.model.Payment;
import com.careflow.model.ServiceItem;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.observer.EventBus;
import com.careflow.service.BillingService;
import com.careflow.service.Session;
import com.careflow.service.builder.InvoiceBuilder;
import com.careflow.util.Money;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Core billing and payment business rules.
 * Authorization is enforced externally by BillingServiceProxy.
 */
public class BillingServiceImpl implements BillingService {

    private final TransactionManager tx;
    private final InvoiceDao invoiceDao;
    private final PaymentDao paymentDao;
    private final ServiceItemDao serviceItemDao;
    private final ActivityLogDao activityLogDao;
    private final EventBus events;
    private final Session session;

    public BillingServiceImpl(TransactionManager tx,
                              InvoiceDao invoiceDao,
                              PaymentDao paymentDao,
                              ServiceItemDao serviceItemDao,
                              ActivityLogDao activityLogDao,
                              EventBus events,
                              Session session) {
        this.tx = tx;
        this.invoiceDao = invoiceDao;
        this.paymentDao = paymentDao;
        this.serviceItemDao = serviceItemDao;
        this.activityLogDao = activityLogDao;
        this.events = events;
        this.session = session;
    }

    @Override
    public Invoice createInvoice(int patientId, Integer appointmentId,
                                 List<ServiceItem> services, long consultationFeePiasters,
                                 long discountPiasters) {
        int actorId = session.getCurrentUser().getId();

        InvoiceBuilder builder = new InvoiceBuilder()
                .forPatient(patientId)
                .forAppointment(appointmentId)
                .createdBy(actorId)
                .discount(discountPiasters);

        if (consultationFeePiasters > 0) {
            builder.addConsultationFee(consultationFeePiasters);
        }
        if (services != null) {
            for (ServiceItem service : services) {
                builder.addService(service);
            }
        }
        Invoice invoice = builder.build();
        if (invoice.getItems().isEmpty()) {
            throw new ValidationException("Add at least one item or consultation fee to the invoice.");
        }

        Invoice saved = tx.write(conn -> {
            int invoiceId = invoiceDao.insert(conn, invoice);
            for (InvoiceItem line : invoice.getItems()) {
                line.setInvoiceId(invoiceId);
                invoiceDao.insertItem(conn, line);
            }
            activityLogDao.log(conn, actorId, "INVOICE_CREATED",
                    invoice.getNumber() + " (" + Money.format(invoice.getTotal()) + ")");
            return invoice;
        });

        events.publish(EventType.INVOICE);
        return saved;
    }

    @Override
    public void applyDiscount(int invoiceId, long discountPiasters) {
        if (invoiceId <= 0) {
            throw new ValidationException("Select a valid invoice.");
        }
        if (discountPiasters < 0) {
            throw new ValidationException("Discount cannot be negative.");
        }
        int actorId = session.getCurrentUser().getId();

        tx.write(conn -> {
            InvoiceBalance balance = invoiceDao.findBalance(conn, invoiceId)
                    .orElseThrow(() -> new BusinessRuleException("Invoice not found."));
            if (discountPiasters > balance.subtotal()) {
                throw new BusinessRuleException("Discount cannot exceed the invoice subtotal.");
            }
            if (balance.subtotal() - discountPiasters < balance.paid()) {
                throw new BusinessRuleException(
                        "Discount cannot reduce total below amount already paid.");
            }
            invoiceDao.updateDiscount(conn, invoiceId, discountPiasters);
            activityLogDao.log(conn, actorId, "DISCOUNT_APPLIED",
                    "Invoice #" + invoiceId + " discount " + Money.format(discountPiasters));
            return null;
        });

        events.publish(EventType.INVOICE);
    }

    @Override
    public Payment recordPayment(int invoiceId, long amountPiasters,
                                 PaymentMethod method, String requestToken) {
        if (invoiceId <= 0) {
            throw new ValidationException("Select a valid invoice.");
        }
        if (amountPiasters <= 0) {
            throw new ValidationException("Payment amount must be greater than zero.");
        }
        if (method == null) {
            throw new ValidationException("Select a payment method.");
        }
        if (requestToken == null || requestToken.isBlank()) {
            throw new ValidationException("Payment request token is missing.");
        }

        int actorId = session.getCurrentUser().getId();
        String token = requestToken.trim();

        Payment saved = tx.write(conn -> {
            // Idempotency check protects against accidental double-clicks or retries.
            if (paymentDao.existsByRequestToken(conn, token)) {
                throw new BusinessRuleException(
                        "This payment request was already processed.");
            }

            InvoiceBalance balance = invoiceDao.findBalance(conn, invoiceId)
                    .orElseThrow(() -> new BusinessRuleException("Invoice not found."));
            if (balance.remaining() <= 0) {
                throw new BusinessRuleException("This invoice is already paid in full.");
            }
            if (amountPiasters > balance.remaining()) {
                throw new BusinessRuleException(
                        "Payment exceeds remaining balance (" + Money.format(balance.remaining()) + ").");
            }

            Payment payment = new Payment(0, invoiceId, amountPiasters, method,
                    token, actorId, LocalDateTime.now());
            paymentDao.insert(conn, payment);

            activityLogDao.log(conn, actorId, "PAYMENT",
                    "Invoice #" + invoiceId + " " + Money.format(amountPiasters) + " (" + method + ")");
            return payment;
        });

        events.publish(EventType.INVOICE);
        return saved;
    }

    @Override
    public Invoice details(int invoiceId) {
        if (invoiceId <= 0) {
            throw new ValidationException("Select a valid invoice.");
        }
        return tx.read(conn -> {
            Invoice invoice = invoiceDao.findById(conn, invoiceId)
                    .orElseThrow(() -> new BusinessRuleException("Invoice not found."));
            invoice.setPayments(paymentDao.findByInvoice(conn, invoiceId));
            return invoice;
        });
    }

    @Override
    public List<InvoiceSummaryView> allInvoices() {
        return tx.read(invoiceDao::findAllSummaries);
    }

    @Override
    public List<InvoiceSummaryView> outstanding() {
        return tx.read(invoiceDao::findOutstanding);
    }

    @Override
    public List<ServiceItem> serviceItems() {
        return tx.read(serviceItemDao::findAll);
    }

    @Override
    public ServiceItem addServiceItem(ServiceItem item) {
        if (item == null || item.getName() == null || item.getName().isBlank()) {
            throw new ValidationException("Service name is required.");
        }
        if (item.getPrice() < 0) {
            throw new ValidationException("Service price cannot be negative.");
        }
        return tx.write(conn -> {
            item.setName(item.getName().trim());
            serviceItemDao.insert(conn, item);
            return item;
        });
    }
}
