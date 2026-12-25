package com.rentx.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "bookings")
public class Booking {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(nullable = false)
	private UserAccount customer;

	@ManyToOne(fetch = FetchType.EAGER, optional = false)
	@JoinColumn(nullable = false)
	private Car car;

	@Column(nullable = false)
	private LocalDate pickupDate;

	@Column(nullable = false)
	private LocalDate returnDate;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal totalPrice;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 24)
	private BookingStatus status = BookingStatus.PENDING_PAYMENT;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected Booking() {
	}

	public Booking(UserAccount customer, Car car, LocalDate pickupDate, LocalDate returnDate, BigDecimal totalPrice) {
		this.customer = customer;
		this.car = car;
		this.pickupDate = pickupDate;
		this.returnDate = returnDate;
		this.totalPrice = totalPrice;
	}

	@PrePersist
	void onCreate() { createdAt = Instant.now(); }

	public void setStatus(BookingStatus status) { this.status = status; }
	public Long getId() { return id; }
	public UserAccount getCustomer() { return customer; }
	public Car getCar() { return car; }
	public LocalDate getPickupDate() { return pickupDate; }
	public LocalDate getReturnDate() { return returnDate; }
	public BigDecimal getTotalPrice() { return totalPrice; }
	public BookingStatus getStatus() { return status; }
	public Instant getCreatedAt() { return createdAt; }
}
