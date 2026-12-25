package com.rentx.service;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentx.domain.BookingStatus;
import com.rentx.domain.Car;
import com.rentx.dto.ApiDtos.CarView;
import com.rentx.dto.CarRequest;
import com.rentx.domain.CarStatus;
import com.rentx.repository.BookingRepository;
import com.rentx.repository.CarRepository;
import com.rentx.repository.MaintenanceRecordRepository;

@Service
public class CarService {
	private final CarRepository cars;
	private final BookingRepository bookings;
	private final MaintenanceRecordRepository maintenance;

	public CarService(CarRepository cars, BookingRepository bookings, MaintenanceRecordRepository maintenance) {
		this.cars = cars;
		this.bookings = bookings;
		this.maintenance = maintenance;
	}

	public List<CarView> search(String query, String brand, String category, String fuelType,
			java.math.BigDecimal minPrice, java.math.BigDecimal maxPrice, LocalDate pickup, LocalDate returning) {
		return cars.findAllByActiveTrueOrderByIdDesc().stream()
				.filter(car -> query == null || contains(car.getBrand() + " " + car.getModel() + " "
						+ car.getDescription(), query))
				.filter(car -> brand == null || contains(car.getBrand(), brand))
				.filter(car -> category == null || contains(car.getCategory(), category))
				.filter(car -> fuelType == null || contains(car.getFuelType(), fuelType))
				.filter(car -> minPrice == null || car.getDailyRate().compareTo(minPrice) >= 0)
				.filter(car -> maxPrice == null || car.getDailyRate().compareTo(maxPrice) <= 0)
				.filter(car -> pickup == null || returning == null || isAvailable(car.getId(), pickup, returning))
				.map(this::view).toList();
	}

	public CarView get(Long id) {
		return view(findActive(id));
	}

	public boolean isAvailable(Long carId, LocalDate pickup, LocalDate returning) {
		validateDates(pickup, returning);
		Car car = findActive(carId);
		if (car.getStatus() == com.rentx.domain.CarStatus.MAINTENANCE) {
			return false;
		}
		boolean bookingConflict = bookings.existsByCar_IdAndStatusInAndPickupDateLessThanAndReturnDateGreaterThan(
				carId, List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED), returning, pickup);
		boolean maintenanceConflict = maintenance.existsByCar_IdAndStartDateLessThanAndEndDateGreaterThan(
				carId, returning, pickup);
		return !bookingConflict && !maintenanceConflict;
	}

	@Transactional
	public CarView create(CarRequest request) {
		if (cars.existsByLicensePlateIgnoreCase(request.licensePlate().trim())) {
			throw new ApiException(HttpStatus.CONFLICT, "That license plate is already in use.");
		}
		validateImageUrl(request.imageUrl());
		return CarView.from(cars.save(toCar(request)));
	}

	@Transactional
	public CarView update(Long id, CarRequest request) {
		Car car = findActive(id);
		validateImageUrl(request.imageUrl());
		cars.findAllByActiveTrueOrderByIdDesc().stream()
				.filter(other -> !other.getId().equals(id)
						&& other.getLicensePlate().equalsIgnoreCase(request.licensePlate().trim()))
				.findFirst()
				.ifPresent(other -> { throw new ApiException(HttpStatus.CONFLICT,
						"That license plate is already in use."); });
		car.update(request.brand().trim(), request.model().trim(), request.year(), request.category().trim(),
				request.fuelType().trim(), request.transmission().trim(), request.seats(), request.dailyRate(),
				request.licensePlate().trim().toUpperCase(Locale.ROOT), request.imageUrl(), request.description(),
				request.condition());
		return CarView.from(car);
	}

	@Transactional
	public void delete(Long id) {
		Car car = findActive(id);
		car.setActive(false);
	}

	@Transactional
	public CarView updateStatus(Long id, CarStatus status) {
		if (status != CarStatus.AVAILABLE && status != CarStatus.MAINTENANCE) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Fleet status must be AVAILABLE or MAINTENANCE; rented status is determined by bookings.");
		}
		Car car = findActive(id);
		car.setStatus(status);
		return CarView.from(car);
	}

	private Car toCar(CarRequest request) {
		return new Car(request.brand().trim(), request.model().trim(), request.year(), request.category().trim(),
				request.fuelType().trim(), request.transmission().trim(), request.seats(), request.dailyRate(),
				request.licensePlate().trim().toUpperCase(Locale.ROOT), request.imageUrl(), request.description(),
				request.condition());
	}

	private void validateImageUrl(String imageUrl) {
		if (imageUrl == null || imageUrl.isBlank()) {
			return;
		}
		try {
			URI uri = URI.create(imageUrl.trim());
			if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
					|| "https".equalsIgnoreCase(uri.getScheme()))) {
				throw new IllegalArgumentException("Invalid image URL");
			}
		} catch (IllegalArgumentException exception) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Image URL must be a valid HTTP or HTTPS URL.");
		}
	}

	private Car findActive(Long id) {
		return cars.findByIdAndActiveTrue(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Car not found."));
	}

	private CarView view(Car car) {
		if (car.getStatus() == com.rentx.domain.CarStatus.MAINTENANCE) {
			return CarView.from(car, com.rentx.domain.CarStatus.MAINTENANCE);
		}
		LocalDate today = LocalDate.now();
		LocalDate tomorrow = today.plusDays(1);
		if (maintenance.existsByCar_IdAndStartDateLessThanAndEndDateGreaterThan(
				car.getId(), tomorrow, today)) {
			return CarView.from(car, com.rentx.domain.CarStatus.MAINTENANCE);
		}
		boolean rented = bookings.existsByCar_IdAndStatusInAndPickupDateLessThanAndReturnDateGreaterThan(
				car.getId(), List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED), tomorrow, today);
		return CarView.from(car, rented ? com.rentx.domain.CarStatus.RENTED : com.rentx.domain.CarStatus.AVAILABLE);
	}

	private boolean contains(String value, String part) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(part.trim().toLowerCase(Locale.ROOT));
	}

	public static void validateDates(LocalDate pickup, LocalDate returning) {
		if (pickup == null || returning == null || pickup.isBefore(LocalDate.now()) || !returning.isAfter(pickup)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Choose a pickup date today or later and a return date after pickup.");
		}
	}
}
