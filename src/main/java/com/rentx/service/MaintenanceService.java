package com.rentx.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentx.domain.BookingStatus;
import com.rentx.domain.Car;
import com.rentx.domain.MaintenanceRecord;
import com.rentx.dto.ApiDtos.MaintenanceView;
import com.rentx.dto.MaintenanceRequest;
import com.rentx.repository.BookingRepository;
import com.rentx.repository.CarRepository;
import com.rentx.repository.MaintenanceRecordRepository;

@Service
public class MaintenanceService {
	private final CarRepository cars;
	private final BookingRepository bookings;
	private final MaintenanceRecordRepository records;

	public MaintenanceService(CarRepository cars, BookingRepository bookings, MaintenanceRecordRepository records) {
		this.cars = cars;
		this.bookings = bookings;
		this.records = records;
	}

	public List<MaintenanceView> list() {
		return records.findAllByOrderByStartDateDesc().stream().map(MaintenanceView::from).toList();
	}

	@Transactional
	public MaintenanceView create(MaintenanceRequest request) {
		if (!request.endDate().isAfter(request.startDate())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Maintenance end date must be after its start date.");
		}
		Car car = cars.findActiveForUpdate(request.carId())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Car not found."));
		if (bookings.existsByCar_IdAndStatusInAndPickupDateLessThanAndReturnDateGreaterThan(
				car.getId(), List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED),
				request.endDate(), request.startDate())) {
			throw new ApiException(HttpStatus.CONFLICT, "Maintenance dates overlap an active booking.");
		}
		if (records.existsByCar_IdAndStartDateLessThanAndEndDateGreaterThan(
				car.getId(), request.endDate(), request.startDate())) {
			throw new ApiException(HttpStatus.CONFLICT, "Maintenance dates overlap another service record.");
		}
		return MaintenanceView.from(records.save(new MaintenanceRecord(car, request.serviceType().trim(),
				request.startDate(), request.endDate(), request.notes())));
	}

	@Transactional
	public void delete(Long id) {
		MaintenanceRecord record = records.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Maintenance record not found."));
		records.delete(record);
	}
}
