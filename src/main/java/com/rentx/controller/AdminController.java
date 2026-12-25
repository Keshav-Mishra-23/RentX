package com.rentx.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentx.domain.BookingStatus;
import com.rentx.domain.UserRole;
import com.rentx.dto.ApiDtos.BookingView;
import com.rentx.dto.ApiDtos.DashboardView;
import com.rentx.dto.ApiDtos.MaintenanceView;
import com.rentx.dto.ApiDtos.UserView;
import com.rentx.dto.AccountStatusRequest;
import com.rentx.dto.MaintenanceRequest;
import com.rentx.repository.BookingRepository;
import com.rentx.repository.CarRepository;
import com.rentx.repository.MaintenanceRecordRepository;
import com.rentx.repository.UserAccountRepository;
import com.rentx.service.BookingService;
import com.rentx.service.CarService;
import com.rentx.service.MaintenanceService;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
	private final UserAccountRepository users;
	private final CarRepository cars;
	private final BookingRepository bookings;
	private final MaintenanceRecordRepository maintenanceRecords;
	private final BookingService bookingService;
	private final CarService carService;
	private final MaintenanceService maintenanceService;

	public AdminController(UserAccountRepository users, CarRepository cars, BookingRepository bookings,
			MaintenanceRecordRepository maintenanceRecords, BookingService bookingService, CarService carService,
			MaintenanceService maintenanceService) {
		this.users = users;
		this.cars = cars;
		this.bookings = bookings;
		this.maintenanceRecords = maintenanceRecords;
		this.bookingService = bookingService;
		this.carService = carService;
		this.maintenanceService = maintenanceService;
	}

	@GetMapping("/customers")
	public List<UserView> customers() {
		return users.findAllByRoleOrderByCreatedAtDesc(UserRole.CUSTOMER).stream().map(UserView::from).toList();
	}

	@PutMapping("/customers/{id}/status")
	@Transactional
	public UserView updateCustomerStatus(@PathVariable Long id, @RequestBody AccountStatusRequest request) {
		var customer = users.findById(id)
				.filter(account -> account.getRole() == UserRole.CUSTOMER)
				.orElseThrow(() -> new com.rentx.service.ApiException(HttpStatus.NOT_FOUND, "Customer not found."));
		customer.setActive(request.active());
		return UserView.from(customer);
	}

	@GetMapping("/bookings")
	public List<BookingView> bookings() {
		return bookingService.all();
	}

	@PostMapping("/bookings/{id}/cancel")
	public BookingView cancelBooking(@PathVariable Long id) {
		return bookingService.adminCancel(id);
	}

	@GetMapping("/maintenance")
	public List<MaintenanceView> maintenance() {
		return maintenanceService.list();
	}

	@PostMapping("/maintenance")
	@ResponseStatus(HttpStatus.CREATED)
	public MaintenanceView addMaintenance(@Valid @RequestBody MaintenanceRequest request) {
		return maintenanceService.create(request);
	}

	@DeleteMapping("/maintenance/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteMaintenance(@PathVariable Long id) {
		maintenanceService.delete(id);
	}

	@GetMapping("/dashboard")
	public DashboardView dashboard() {
		var fleet = carService.search(null, null, null, null, null, null, null, null);
		long available = fleet.stream()
				.filter(car -> car.status() == com.rentx.domain.CarStatus.AVAILABLE).count();
		long rented = fleet.stream()
				.filter(car -> car.status() == com.rentx.domain.CarStatus.RENTED).count();
		return new DashboardView(users.countByRole(UserRole.CUSTOMER),
				cars.findAllByActiveTrueOrderByIdDesc().size(), available, rented,
				bookings.countByStatus(BookingStatus.CONFIRMED),
				bookings.sumByStatus(BookingStatus.CONFIRMED),
				maintenanceRecords.count());
	}
}
