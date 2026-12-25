package com.rentx.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentx.domain.Booking;
import com.rentx.domain.BookingStatus;

public interface BookingRepository extends JpaRepository<Booking, Long> {
	boolean existsByCar_IdAndStatusInAndPickupDateLessThanAndReturnDateGreaterThan(
			Long carId, List<BookingStatus> statuses, LocalDate returnDate, LocalDate pickupDate);

	@EntityGraph(attributePaths = {"customer", "car"})
	List<Booking> findAllByCustomer_IdOrderByCreatedAtDesc(Long customerId);

	@EntityGraph(attributePaths = {"customer", "car"})
	List<Booking> findAllByOrderByCreatedAtDesc();

	@Query("select count(b) from Booking b where b.status = :status")
	long countByStatus(@Param("status") BookingStatus status);

	@Query("select coalesce(sum(b.totalPrice), 0) from Booking b where b.status = :status")
	java.math.BigDecimal sumByStatus(@Param("status") BookingStatus status);
}
