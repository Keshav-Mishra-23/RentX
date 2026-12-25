package com.rentx.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentx.dto.ApiDtos.CarView;
import com.rentx.dto.CarStatusRequest;
import com.rentx.dto.CarRequest;
import com.rentx.dto.BookingRequest;
import com.rentx.service.ApiException;
import com.rentx.service.CarService;

@RestController
@RequestMapping("/api")
public class CarController {
	private final CarService cars;

	public CarController(CarService cars) {
		this.cars = cars;
	}

	@GetMapping("/cars")
	public List<CarView> search(@RequestParam(required = false) String q,
			@RequestParam(required = false) String brand,
			@RequestParam(required = false) String category,
			@RequestParam(required = false) String fuelType,
			@RequestParam(required = false) BigDecimal minPrice,
			@RequestParam(required = false) BigDecimal maxPrice,
			@RequestParam(required = false) LocalDate pickup,
			@RequestParam(required = false) LocalDate returning) {
		if ((pickup == null) != (returning == null)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Provide both pickup and return dates.");
		}
		if (minPrice != null && minPrice.signum() < 0 || maxPrice != null && maxPrice.signum() < 0
				|| minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Provide a valid price range.");
		}
		return cars.search(q, brand, category, fuelType, minPrice, maxPrice, pickup, returning);
	}

	@GetMapping("/cars/availability")
	public Map<String, Object> availability(@RequestParam Long carId, @RequestParam LocalDate pickup,
			@RequestParam LocalDate returning) {
		boolean available = cars.isAvailable(carId, pickup, returning);
		return Map.of("carId", carId, "pickupDate", pickup, "returnDate", returning, "available", available);
	}

	@GetMapping("/cars/{id}")
	public CarView get(@PathVariable Long id) {
		return cars.get(id);
	}

	@PostMapping("/admin/cars")
	@ResponseStatus(HttpStatus.CREATED)
	public CarView create(@Valid @RequestBody CarRequest request) {
		return cars.create(request);
	}

	@PutMapping("/admin/cars/{id}")
	public CarView update(@PathVariable Long id, @Valid @RequestBody CarRequest request) {
		return cars.update(id, request);
	}

	@PutMapping("/admin/cars/{id}/status")
	public CarView updateStatus(@PathVariable Long id, @Valid @RequestBody CarStatusRequest request) {
		return cars.updateStatus(id, request.status());
	}

	@DeleteMapping("/admin/cars/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable Long id) {
		cars.delete(id);
	}
}
