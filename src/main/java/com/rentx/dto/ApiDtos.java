package com.rentx.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.rentx.domain.Booking;
import com.rentx.domain.Car;
import com.rentx.domain.CarStatus;
import com.rentx.domain.MaintenanceRecord;
import com.rentx.domain.UserAccount;

public final class ApiDtos {
	private ApiDtos() {
	}

	public record UserView(Long id, String fullName, String email, String phone, String role,
			boolean active, Instant createdAt) {
		public static UserView from(UserAccount user) {
			return new UserView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
					user.getRole().name(), user.isActive(), user.getCreatedAt());
		}
	}

	public record CarView(Long id, String brand, String model, int year, String category, String fuelType,
			String transmission, int seats, BigDecimal dailyRate, String licensePlate, String imageUrl,
			String description, CarStatus status, String condition) {
		public static CarView from(Car car) {
			return from(car, car.getStatus());
		}

		public static CarView from(Car car, CarStatus status) {
			return new CarView(car.getId(), car.getBrand(), car.getModel(), car.getYear(), car.getCategory(),
					car.getFuelType(), car.getTransmission(), car.getSeats(), car.getDailyRate(),
					car.getLicensePlate(), car.getImageUrl(), car.getDescription(), status, car.getCondition().name());
		}
	}

	public record BookingView(Long id, Long carId, String carName, String licensePlate, LocalDate pickupDate,
			LocalDate returnDate, BigDecimal totalPrice, String status, Instant createdAt, String customerName,
			String customerEmail) {
		public static BookingView from(Booking booking) {
			return new BookingView(booking.getId(), booking.getCar().getId(),
					booking.getCar().getBrand() + " " + booking.getCar().getModel(),
					booking.getCar().getLicensePlate(), booking.getPickupDate(), booking.getReturnDate(),
					booking.getTotalPrice(), booking.getStatus().name(), booking.getCreatedAt(),
					booking.getCustomer().getFullName(), booking.getCustomer().getEmail());
		}
	}

	public record MaintenanceView(Long id, Long carId, String carName, String serviceType, LocalDate startDate,
			LocalDate endDate, String notes) {
		public static MaintenanceView from(MaintenanceRecord record) {
			return new MaintenanceView(record.getId(), record.getCar().getId(),
					record.getCar().getBrand() + " " + record.getCar().getModel(), record.getServiceType(),
					record.getStartDate(), record.getEndDate(), record.getNotes());
		}
	}

	public record DashboardView(long customers, long cars, long availableCars, long rentedCars,
			long activeBookings, BigDecimal confirmedRevenue, long maintenanceRecords) {
	}
}
