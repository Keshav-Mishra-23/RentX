package com.rentx.controller;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentx.dto.ApiDtos.BookingView;
import com.rentx.dto.BookingRequest;
import com.rentx.service.BookingService;
import com.rentx.service.CurrentUserService;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
	private final BookingService bookings;
	private final CurrentUserService currentUser;

	public BookingController(BookingService bookings, CurrentUserService currentUser) {
		this.bookings = bookings;
		this.currentUser = currentUser;
	}

	@GetMapping
	public List<BookingView> history() {
		return bookings.history(currentUser.requireCurrentUser());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public BookingView create(@Valid @RequestBody BookingRequest request) {
		return bookings.create(request, currentUser.requireCurrentUser());
	}

	@PostMapping("/{id}/demo-payment")
	public Map<String, Object> demoPayment(@PathVariable Long id) {
		var payment = bookings.payDemo(id, currentUser.requireCurrentUser());
		return Map.of("id", payment.getId(), "bookingId", id, "amount", payment.getAmount(),
				"status", payment.getStatus(), "reference", payment.getReference(),
				"demo", true, "notice", "Test payment only; no real money was charged.");
	}

	@PostMapping("/{id}/cancel")
	public BookingView cancel(@PathVariable Long id) {
		return bookings.cancel(id, currentUser.requireCurrentUser());
	}
}
