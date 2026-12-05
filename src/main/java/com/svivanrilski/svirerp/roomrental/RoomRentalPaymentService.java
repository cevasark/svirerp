package com.svivanrilski.svirerp.roomrental;

import com.svivanrilski.svirerp.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Records fee payments, security deposits and deposit refunds against a room rental.
 * Never changes the rental's status: advancing the workflow is a separate, manual action.
 */
@Service
@Transactional(readOnly = true)
public class RoomRentalPaymentService {

    public static final String TYPE_FEE = "fee";
    public static final String TYPE_DEPOSIT = "deposit";
    public static final String TYPE_DEPOSIT_REFUND = "deposit_refund";

    public static final Set<String> ALLOWED_TYPES = Set.of(TYPE_FEE, TYPE_DEPOSIT, TYPE_DEPOSIT_REFUND);

    public static final Set<String> ALLOWED_PAYMENT_METHODS = Set.of(
            "cash", "check", "zelle", "card", "other"
    );

    private final RoomRentalPaymentRepository paymentRepo;
    private final RoomRentalRepository rentalRepo;

    public RoomRentalPaymentService(RoomRentalPaymentRepository paymentRepo, RoomRentalRepository rentalRepo) {
        this.paymentRepo = paymentRepo;
        this.rentalRepo = rentalRepo;
    }

    public List<RoomRentalPayment> list(UUID rentalId) {
        requireRental(rentalId);
        return paymentRepo.findByRoomRentalIdOrderByPaidDateAscCreatedAtAsc(rentalId);
    }

    /**
     * Saves all given payments in one transaction (all or nothing), so a single receipt split between
     * the fee and the deposit can't be half-recorded.
     */
    @Transactional
    public List<RoomRentalPayment> addPayments(UUID rentalId, List<RoomRentalPayment> payments) {
        RoomRental rental = requireRental(rentalId);
        if (payments == null || payments.isEmpty()) {
            throw new IllegalArgumentException("At least one payment is required.");
        }

        BigDecimal held = paymentRepo.sumByRentalAndType(rentalId, TYPE_DEPOSIT)
                .subtract(paymentRepo.sumByRentalAndType(rentalId, TYPE_DEPOSIT_REFUND));

        List<RoomRentalPayment> toSave = new ArrayList<>();
        for (RoomRentalPayment p : payments) {
            validate(p);
            if (TYPE_DEPOSIT.equals(p.getPaymentType())) {
                held = held.add(p.getAmount());
            } else if (TYPE_DEPOSIT_REFUND.equals(p.getPaymentType())) {
                if (p.getAmount().compareTo(held) > 0) {
                    throw new IllegalArgumentException("Refund of " + p.getAmount()
                            + " exceeds the security deposit currently held (" + held + ").");
                }
                held = held.subtract(p.getAmount());
            }
            toSave.add(RoomRentalPayment.builder()
                    .roomRental(rental)
                    .paymentType(p.getPaymentType())
                    .amount(p.getAmount())
                    .paidDate(p.getPaidDate())
                    .paymentMethod(blankToNull(p.getPaymentMethod()))
                    .notes(blankToNull(p.getNotes()))
                    .build());
        }
        return paymentRepo.saveAll(toSave);
    }

    @Transactional
    public void delete(UUID rentalId, UUID paymentId) {
        RoomRentalPayment payment = paymentRepo.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("RoomRentalPayment", paymentId));
        if (!payment.getRoomRental().getId().equals(rentalId)) {
            throw new ResourceNotFoundException("RoomRentalPayment", paymentId);
        }
        if (TYPE_DEPOSIT.equals(payment.getPaymentType())) {
            BigDecimal heldAfter = paymentRepo.sumByRentalAndType(rentalId, TYPE_DEPOSIT)
                    .subtract(payment.getAmount())
                    .subtract(paymentRepo.sumByRentalAndType(rentalId, TYPE_DEPOSIT_REFUND));
            if (heldAfter.signum() < 0) {
                throw new IllegalArgumentException(
                        "Deleting this deposit would leave more refunded than received. Delete the refund first.");
            }
        }
        paymentRepo.delete(payment);
    }

    public static void validatePaymentMethod(String method) {
        if (method != null && !method.isBlank() && !ALLOWED_PAYMENT_METHODS.contains(method)) {
            throw new IllegalArgumentException("Invalid payment method: " + method + ". Allowed: " + ALLOWED_PAYMENT_METHODS);
        }
    }

    private void validate(RoomRentalPayment p) {
        if (p == null) {
            throw new IllegalArgumentException("Payment is required.");
        }
        if (p.getPaymentType() == null || !ALLOWED_TYPES.contains(p.getPaymentType())) {
            throw new IllegalArgumentException("Invalid payment type: " + p.getPaymentType() + ". Allowed: " + ALLOWED_TYPES);
        }
        if (p.getAmount() == null || p.getAmount().signum() <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero.");
        }
        if (p.getPaidDate() == null) {
            throw new IllegalArgumentException("Payment date is required.");
        }
        if (p.getNotes() != null && p.getNotes().length() > 500) {
            throw new IllegalArgumentException("Payment notes must be 500 characters or fewer.");
        }
        validatePaymentMethod(p.getPaymentMethod());
    }

    private RoomRental requireRental(UUID rentalId) {
        return rentalRepo.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("RoomRental", rentalId));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
