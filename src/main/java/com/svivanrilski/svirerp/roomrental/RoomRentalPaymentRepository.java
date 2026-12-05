package com.svivanrilski.svirerp.roomrental;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface RoomRentalPaymentRepository extends JpaRepository<RoomRentalPayment, UUID> {

    List<RoomRentalPayment> findByRoomRentalIdOrderByPaidDateAscCreatedAtAsc(UUID roomRentalId);

    long countByRoomRentalId(UUID roomRentalId);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM RoomRentalPayment p " +
           "WHERE p.roomRental.id = :rentalId AND p.paymentType = :type")
    BigDecimal sumByRentalAndType(@Param("rentalId") UUID rentalId, @Param("type") String type);
}
