package com.careflow.service.builder;

import com.careflow.exception.ValidationException;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceItem;
import com.careflow.model.ServiceItem;
import com.careflow.model.enums.ItemType;

/**
 * Builder pattern for constructing a validated Invoice with optional items and discount.
 */
public class InvoiceBuilder {

    private final Invoice invoice = new Invoice();

    public InvoiceBuilder forPatient(int patientId) {
        invoice.setPatientId(patientId);
        return this;
    }

    public InvoiceBuilder forAppointment(Integer appointmentId) {
        invoice.setAppointmentId(appointmentId);
        return this;
    }

    public InvoiceBuilder createdBy(int userId) {
        invoice.setCreatedBy(userId);
        return this;
    }

    public InvoiceBuilder addConsultationFee(long feePiasters) {
        return addConsultationFee("Consultation fee", feePiasters);
    }

    public InvoiceBuilder addConsultationFee(String description, long feePiasters) {
        if (feePiasters < 0) {
            throw new ValidationException("Consultation fee cannot be negative.");
        }
        invoice.addItem(new InvoiceItem(0, 0, ItemType.CONSULTATION,
                description == null || description.isBlank() ? "Consultation fee" : description,
                1, feePiasters, null));
        return this;
    }

    public InvoiceBuilder addService(ServiceItem service) {
        if (service == null) {
            return this;
        }
        return addService(service, 1);
    }

    public InvoiceBuilder addService(ServiceItem service, int quantity) {
        if (service == null) {
            return this;
        }
        if (quantity <= 0) {
            throw new ValidationException("Service quantity must be positive.");
        }
        invoice.addItem(new InvoiceItem(0, 0, ItemType.SERVICE,
                service.getName(), quantity, service.getPrice(), null));
        return this;
    }

    public InvoiceBuilder addMedication(String description, int quantity,
                                        long unitPricePiasters, Integer dispenseId) {
        if (quantity <= 0) {
            throw new ValidationException("Medication quantity must be positive.");
        }
        if (unitPricePiasters < 0) {
            throw new ValidationException("Medication price cannot be negative.");
        }
        invoice.addItem(new InvoiceItem(0, 0, ItemType.MEDICATION,
                description, quantity, unitPricePiasters, dispenseId));
        return this;
    }

    public InvoiceBuilder discount(long discountPiasters) {
        invoice.setDiscount(discountPiasters);
        return this;
    }

    public Invoice build() {
        if (invoice.getPatientId() <= 0) {
            throw new ValidationException("Invoice requires a valid patient.");
        }
        if (invoice.getCreatedBy() <= 0) {
            throw new ValidationException("Invoice requires a valid creator.");
        }
        if (invoice.getDiscount() < 0) {
            throw new ValidationException("Discount cannot be negative.");
        }
        if (invoice.getDiscount() > invoice.getSubtotal()) {
            throw new ValidationException("Discount cannot exceed the invoice subtotal.");
        }
        return invoice;
    }
}
