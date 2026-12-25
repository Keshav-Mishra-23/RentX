package com.rentx.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cars")
public class Car {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 60)
	private String brand;

	@Column(nullable = false, length = 80)
	private String model;

	@Column(name = "model_year", nullable = false)
	private int year;

	@Column(nullable = false, length = 40)
	private String category;

	@Column(nullable = false, length = 30)
	private String fuelType;

	@Column(nullable = false, length = 30)
	private String transmission;

	@Column(nullable = false)
	private int seats;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal dailyRate;

	@Column(nullable = false, unique = true, length = 24)
	private String licensePlate;

	@Column(length = 500)
	private String imageUrl;

	@Column(length = 1200)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private CarStatus status = CarStatus.AVAILABLE;

	@Enumerated(EnumType.STRING)
	@Column(name = "vehicle_condition", nullable = false, length = 20)
	private VehicleCondition condition = VehicleCondition.GOOD;

	@Column(nullable = false)
	private boolean active = true;

	protected Car() {
	}

	public Car(String brand, String model, int year, String category, String fuelType, String transmission,
			int seats, BigDecimal dailyRate, String licensePlate, String imageUrl, String description) {
		this(brand, model, year, category, fuelType, transmission, seats, dailyRate, licensePlate, imageUrl,
				description, VehicleCondition.GOOD);
	}

	public Car(String brand, String model, int year, String category, String fuelType, String transmission,
			int seats, BigDecimal dailyRate, String licensePlate, String imageUrl, String description,
			VehicleCondition condition) {
		this.brand = brand;
		this.model = model;
		this.year = year;
		this.category = category;
		this.fuelType = fuelType;
		this.transmission = transmission;
		this.seats = seats;
		this.dailyRate = dailyRate;
		this.licensePlate = licensePlate;
		this.imageUrl = imageUrl;
		this.description = description;
		this.condition = condition;
	}

	public void update(String brand, String model, int year, String category, String fuelType, String transmission,
			int seats, BigDecimal dailyRate, String licensePlate, String imageUrl, String description,
			VehicleCondition condition) {
		this.brand = brand;
		this.model = model;
		this.year = year;
		this.category = category;
		this.fuelType = fuelType;
		this.transmission = transmission;
		this.seats = seats;
		this.dailyRate = dailyRate;
		this.licensePlate = licensePlate;
		this.imageUrl = imageUrl;
		this.description = description;
		this.condition = condition;
	}

	public void setActive(boolean active) { this.active = active; }
	public void setStatus(CarStatus status) { this.status = status; }
	public Long getId() { return id; }
	public String getBrand() { return brand; }
	public String getModel() { return model; }
	public int getYear() { return year; }
	public String getCategory() { return category; }
	public String getFuelType() { return fuelType; }
	public String getTransmission() { return transmission; }
	public int getSeats() { return seats; }
	public BigDecimal getDailyRate() { return dailyRate; }
	public String getLicensePlate() { return licensePlate; }
	public String getImageUrl() { return imageUrl; }
	public String getDescription() { return description; }
	public CarStatus getStatus() { return status; }
	public VehicleCondition getCondition() { return condition; }
	public boolean isActive() { return active; }
}
