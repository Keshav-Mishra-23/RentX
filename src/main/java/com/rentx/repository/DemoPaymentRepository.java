package com.rentx.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rentx.domain.DemoPayment;

public interface DemoPaymentRepository extends JpaRepository<DemoPayment, Long> {
	Optional<DemoPayment> findByBooking_Id(Long bookingId);
}
