package com.rentx.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MaintenanceRequest(
		@NotNull Long carId,
		@NotBlank @Size(max = 120) String serviceType,
		@NotNull LocalDate startDate,
		@NotNull LocalDate endDate,
		@Size(max = 1000) String notes) {
}
