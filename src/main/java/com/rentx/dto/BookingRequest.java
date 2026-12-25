package com.rentx.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record BookingRequest(
		@NotNull Long carId,
		@NotNull LocalDate pickupDate,
		@NotNull LocalDate returnDate) {
}
