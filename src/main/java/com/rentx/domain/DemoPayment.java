package com.rentx.domain;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "demo_payments")
public class DemoPayment {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(nullable = false, unique = true)
	private Booking booking;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status = PaymentStatus.DEMO_APPROVED;

	@Column(nullable = false, length = 80)
	private String reference;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected DemoPayment() {
	}

	public DemoPayment(Booking booking, BigDecimal amount, String reference) {
		this.booking = booking;
		this.amount = amount;
		this.reference = reference;
	}

	@PrePersist
	void onCreate() { createdAt = Instant.now(); }

	public Long getId() { return id; }
	public Booking getBooking() { return booking; }
	public BigDecimal getAmount() { return amount; }
	public PaymentStatus getStatus() { return status; }
	public String getReference() { return reference; }
	public Instant getCreatedAt() { return createdAt; }
}
