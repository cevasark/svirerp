package com.svivanrilski.svirerp.roomrental;

import com.svivanrilski.svirerp.common.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoomRentalPaymentServiceTest {

    @Mock private RoomRentalPaymentRepository paymentRepo;
    @Mock private RoomRentalRepository rentalRepo;

    @InjectMocks
    private RoomRentalPaymentService service;

    private final UUID rentalId = UUID.randomUUID();
    private RoomRental rental;

    @BeforeEach
    void setUp() {
        rental = RoomRental.builder().id(rentalId).eventTitle("Reception").build();
        when(rentalRepo.findById(rentalId)).thenReturn(Optional.of(rental));
        when(paymentRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        held(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private void held(BigDecimal received, BigDecimal refunded) {
        when(paymentRepo.sumByRentalAndType(rentalId, "deposit")).thenReturn(received);
        when(paymentRepo.sumByRentalAndType(rentalId, "deposit_refund")).thenReturn(refunded);
    }

    private static RoomRentalPayment payment(String type, String amount, String method) {
        return RoomRentalPayment.builder()
                .paymentType(type)
                .amount(new BigDecimal(amount))
                .paidDate(LocalDate.of(2026, 12, 5))
                .paymentMethod(method)
                .build();
    }

    @Test
    void addPayments_splitFeeAndDeposit_savesBothRowsLinkedToRental() {
        List<RoomRentalPayment> saved = service.addPayments(rentalId, List.of(
                payment("fee", "100.00", "cash"),
                payment("deposit", "200.00", "cash")));

        assertThat(saved).hasSize(2);
        assertThat(saved).extracting(RoomRentalPayment::getPaymentType).containsExactly("fee", "deposit");
        assertThat(saved).allSatisfy(p -> assertThat(p.getRoomRental()).isSameAs(rental));
    }

    @Test
    void addPayments_refundAboveHeld_isRejectedAndNothingSaved() {
        held(new BigDecimal("200.00"), BigDecimal.ZERO);

        assertThatThrownBy(() -> service.addPayments(rentalId, List.of(payment("deposit_refund", "250.00", "cash"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds the security deposit currently held");
        verify(paymentRepo, never()).saveAll(anyList());
    }

    @Test
    void addPayments_partialRefund_isAllowed() {
        held(new BigDecimal("200.00"), new BigDecimal("20.00"));

        List<RoomRentalPayment> saved = service.addPayments(rentalId,
                List.of(payment("deposit_refund", "150.00", "check")));

        assertThat(saved).singleElement().satisfies(p -> {
            assertThat(p.getPaymentType()).isEqualTo("deposit_refund");
            assertThat(p.getAmount()).isEqualByComparingTo("150.00");
        });
    }

    @Test
    void addPayments_refundCountsDepositInSameRequest() {
        List<RoomRentalPayment> saved = service.addPayments(rentalId, List.of(
                payment("deposit", "200.00", "cash"),
                payment("deposit_refund", "200.00", "cash")));

        assertThat(saved).hasSize(2);
    }

    @Test
    void addPayments_invalidType_isRejected() {
        assertThatThrownBy(() -> service.addPayments(rentalId, List.of(payment("tip", "10.00", "cash"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid payment type");
    }

    @Test
    void addPayments_invalidMethod_isRejected() {
        assertThatThrownBy(() -> service.addPayments(rentalId, List.of(payment("fee", "10.00", "crypto"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid payment method");
    }

    @Test
    void addPayments_nonPositiveAmount_isRejected() {
        assertThatThrownBy(() -> service.addPayments(rentalId, List.of(payment("fee", "0.00", "cash"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("greater than zero");
    }

    @Test
    void addPayments_emptyList_isRejected() {
        assertThatThrownBy(() -> service.addPayments(rentalId, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addPayments_unknownRental_throwsNotFound() {
        UUID other = UUID.randomUUID();
        when(rentalRepo.findById(other)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addPayments(other, List.of(payment("fee", "10.00", "cash"))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void delete_paymentOfAnotherRental_isRejected() {
        UUID paymentId = UUID.randomUUID();
        RoomRental otherRental = RoomRental.builder().id(UUID.randomUUID()).build();
        RoomRentalPayment p = payment("fee", "10.00", "cash");
        p.setId(paymentId);
        p.setRoomRental(otherRental);
        when(paymentRepo.findById(paymentId)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.delete(rentalId, paymentId))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(paymentRepo, never()).delete(any());
    }

    @Test
    void delete_depositThatWasPartlyRefunded_isRejected() {
        UUID paymentId = UUID.randomUUID();
        RoomRentalPayment p = payment("deposit", "200.00", "cash");
        p.setId(paymentId);
        p.setRoomRental(rental);
        held(new BigDecimal("200.00"), new BigDecimal("150.00"));
        when(paymentRepo.findById(paymentId)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.delete(rentalId, paymentId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Delete the refund first");
    }

    @Test
    void delete_ownFeePayment_deletes() {
        UUID paymentId = UUID.randomUUID();
        RoomRentalPayment p = payment("fee", "100.00", "cash");
        p.setId(paymentId);
        p.setRoomRental(rental);
        when(paymentRepo.findById(paymentId)).thenReturn(Optional.of(p));

        service.delete(rentalId, paymentId);

        verify(paymentRepo).delete(p);
    }
}
