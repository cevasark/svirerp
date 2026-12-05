package com.svivanrilski.svirerp.roomrental;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One money movement on a room rental:
 * <ul>
 *   <li>{@code fee} - payment toward the rental fee</li>
 *   <li>{@code deposit} - refundable security deposit received (separate from the fee)</li>
 *   <li>{@code deposit_refund} - security deposit returned to the renter; refunding less than was
 *       received means the remainder was kept (e.g. for damages)</li>
 * </ul>
 * Recording a payment never changes the rental's status.
 */
@Entity
@Table(name = "room_rental_payment")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoomRentalPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_rental_id", nullable = false, updatable = false)
    private RoomRental roomRental;

    @Column(name = "payment_type", nullable = false, length = 30)
    private String paymentType;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_date", nullable = false)
    private LocalDate paidDate;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    private void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    private void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
