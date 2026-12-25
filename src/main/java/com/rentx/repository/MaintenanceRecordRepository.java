package com.rentx.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rentx.domain.MaintenanceRecord;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {
	boolean existsByCar_IdAndStartDateLessThanAndEndDateGreaterThan(
			Long carId, LocalDate returnDate, LocalDate pickupDate);
	List<MaintenanceRecord> findAllByOrderByStartDateDesc();
}
