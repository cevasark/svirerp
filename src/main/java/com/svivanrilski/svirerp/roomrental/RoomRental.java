package com.svivanrilski.svirerp.roomrental;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.Formula;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.svivanrilski.svirerp.governance.Trustee;
import com.svivanrilski.svirerp.person.Person;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Church facility room rental agreement.
 * Tracks rental requests, time slots, point-of-contact trustee and the agreed amounts:
 * {@code totalFee} (rental fee charged) and {@code depositAmount} (refundable security deposit required,
 * separate from the fee). Money actually received or refunded lives in {@link RoomRentalPayment}.
 * Status is advanced manually (payments never change it):
 * requested -> slot_confirmed -> deposit_paid ("Spot Reserved") -> confirmed -> completed, or cancelled.
 */
@Entity
@Table(name = "room_rental")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoomRental {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @NotBlank
    @Column(name = "room_name", nullable = false, length = 100)
    @Builder.Default
    private String roomName = "Parish Hall";

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "renter_person_id", nullable = false)
    private Person renterPerson;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contact_trustee_id")
    private Trustee contactTrustee;

    @NotBlank
    @Column(name = "event_title", nullable = false, length = 150)
    private String eventTitle;

    @NotNull
    @Column(name = "start_time", nullable = false)
    private OffsetDateTime startTime;

    @NotNull
    @Column(name = "end_time", nullable = false)
    private OffsetDateTime endTime;

    @Column(name = "estimated_attendees")
    private Integer estimatedAttendees;

    @NotBlank
    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = "requested";

    @NotNull
    @Column(name = "total_fee", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal totalFee = BigDecimal.ZERO;

    @NotNull
    @Column(name = "deposit_amount", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal depositAmount = BigDecimal.ZERO;

    // Read-only totals derived from room_rental_payment (see RoomRentalPayment). Computed in SQL so they
    // work with the paged/EntityGraph list queries without loading the payment rows.

    /** Sum of payments recorded against the rental fee. */
    @Formula("(SELECT COALESCE(SUM(p.amount), 0) FROM room_rental_payment p WHERE p.room_rental_id = id AND p.payment_type = 'fee')")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal feePaid;

    /** Sum of security deposit received. */
    @Formula("(SELECT COALESCE(SUM(p.amount), 0) FROM room_rental_payment p WHERE p.room_rental_id = id AND p.payment_type = 'deposit')")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal depositReceived;

    /** Sum of security deposit returned to the renter. Received minus refunded is still held (or was kept). */
    @Formula("(SELECT COALESCE(SUM(p.amount), 0) FROM room_rental_payment p WHERE p.room_rental_id = id AND p.payment_type = 'deposit_refund')")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal depositRefunded;

    @Column(name = "contract_url", length = 1000)
    private String contractUrl;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    private void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (roomName == null || roomName.isBlank()) roomName = "Parish Hall";
        if (status == null || status.isBlank()) status = "requested";
        if (totalFee == null) totalFee = BigDecimal.ZERO;
        if (depositAmount == null) depositAmount = BigDecimal.ZERO;
    }

    @PreUpdate
    private void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
