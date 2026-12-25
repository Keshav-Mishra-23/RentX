package com.rentx.dto;

import com.rentx.domain.CarStatus;

import jakarta.validation.constraints.NotNull;

public record CarStatusRequest(@NotNull CarStatus status) {
}
