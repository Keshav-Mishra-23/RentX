package com.rentx.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentx.domain.Booking;
import com.rentx.domain.BookingStatus;
import com.rentx.domain.Car;
import com.rentx.domain.DemoPayment;
import com.rentx.domain.UserAccount;
import com.rentx.dto.ApiDtos.BookingView;
import com.rentx.dto.BookingRequest;
import com.rentx.repository.BookingRepository;
import com.rentx.repository.CarRepository;
import com.rentx.repository.DemoPaymentRepository;
import com.rentx.repository.MaintenanceRecordRepository;

@Service
public class BookingService {
	private final BookingRepository bookings;
	private final CarRepository cars;
	private final DemoPaymentRepository payments;
	private final MaintenanceRecordRepository maintenance;

	public BookingService(BookingRepository bookings, CarRepository cars, DemoPaymentRepository payments,
			MaintenanceRecordRepository maintenance) {
		this.bookings = bookings;
		this.cars = cars;
		this.payments = payments;
		this.maintenance = maintenance;
	}

	@Transactional
	public BookingView create(BookingRequest request, UserAccount customer) {
		Car car = cars.findActiveForUpdate(request.carId())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Car not found."));
		CarService.validateDates(request.pickupDate(), request.returnDate());
		if (!carAvailable(car, request.pickupDate(), request.returnDate())) {
			throw new ApiException(HttpStatus.CONFLICT, "This car is not available for those dates.");
		}
		long days = ChronoUnit.DAYS.between(request.pickupDate(), request.returnDate());
		BigDecimal total = car.getDailyRate().multiply(BigDecimal.valueOf(days));
		return BookingView.from(bookings.save(new Booking(customer, car, request.pickupDate(), request.returnDate(), total)));
	}

	public List<BookingView> history(UserAccount customer) {
		return bookings.findAllByCustomer_IdOrderByCreatedAtDesc(customer.getId()).stream()
				.map(BookingView::from).toList();
	}

	public List<BookingView> all() {
		return bookings.findAllByOrderByCreatedAtDesc().stream().map(BookingView::from).toList();
	}

	@Transactional
	public BookingView adminCancel(Long bookingId) {
		Booking booking = bookings.findById(bookingId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));
		if (booking.getStatus() == BookingStatus.CANCELLED) {
			throw new ApiException(HttpStatus.CONFLICT, "This booking is already cancelled.");
		}
		booking.setStatus(BookingStatus.CANCELLED);
		return BookingView.from(booking);
	}

	@Transactional
	public DemoPayment payDemo(Long bookingId, UserAccount customer) {
		Booking booking = ownedBooking(bookingId, customer);
		if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
			throw new ApiException(HttpStatus.CONFLICT, "Only bookings awaiting payment can use demo payment.");
		}
		DemoPayment payment = payments.save(new DemoPayment(booking, booking.getTotalPrice(),
				"DEMO-" + UUID.randomUUID()));
		booking.setStatus(BookingStatus.CONFIRMED);
		return payment;
	}

	@Transactional
	public BookingView cancel(Long bookingId, UserAccount customer) {
		Booking booking = ownedBooking(bookingId, customer);
		if (booking.getStatus() == BookingStatus.CANCELLED || !booking.getPickupDate().isAfter(LocalDate.now())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"Only a future booking that has not already been cancelled can be cancelled.");
		}
		booking.setStatus(BookingStatus.CANCELLED);
		return BookingView.from(booking);
	}

	private Booking ownedBooking(Long id, UserAccount customer) {
		Booking booking = bookings.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));
		if (!booking.getCustomer().getId().equals(customer.getId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "This booking belongs to another account.");
		}
		return booking;
	}

	private boolean carAvailable(Car car, LocalDate pickup, LocalDate returning) {
		if (car.getStatus() == com.rentx.domain.CarStatus.MAINTENANCE) {
			return false;
		}
		return !bookings.existsByCar_IdAndStatusInAndPickupDateLessThanAndReturnDateGreaterThan(
						car.getId(), List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED),
						returning, pickup)
				&& !maintenance.existsByCar_IdAndStartDateLessThanAndEndDateGreaterThan(
						car.getId(), returning, pickup);
	}
}
