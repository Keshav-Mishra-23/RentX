package com.rentx.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.rentx.domain.VehicleCondition;

public record CarRequest(
		@NotBlank @Size(max = 60) String brand,
		@NotBlank @Size(max = 80) String model,
		@Min(1980) @Max(2100) int year,
		@NotBlank @Size(max = 40) String category,
		@NotBlank @Size(max = 30) String fuelType,
		@NotBlank @Size(max = 30) String transmission,
		@Min(1) @Max(20) int seats,
		@NotNull @DecimalMin("0.01") BigDecimal dailyRate,
		@NotBlank @Size(max = 24) String licensePlate,
		@Size(max = 500) String imageUrl,
		@Size(max = 1200) String description,
		@NotNull VehicleCondition condition) {
}
