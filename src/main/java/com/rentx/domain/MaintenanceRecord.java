package com.rentx.domain;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.EAGER, optional = false)
	@JoinColumn(nullable = false)
	private Car car;

	@Column(nullable = false, length = 120)
	private String serviceType;

	@Column(nullable = false)
	private LocalDate startDate;

	@Column(nullable = false)
	private LocalDate endDate;

	@Column(length = 1000)
	private String notes;

	protected MaintenanceRecord() {
	}

	public MaintenanceRecord(Car car, String serviceType, LocalDate startDate, LocalDate endDate, String notes) {
		this.car = car;
		this.serviceType = serviceType;
		this.startDate = startDate;
		this.endDate = endDate;
		this.notes = notes;
	}

	public Long getId() { return id; }
	public Car getCar() { return car; }
	public String getServiceType() { return serviceType; }
	public LocalDate getStartDate() { return startDate; }
	public LocalDate getEndDate() { return endDate; }
	public String getNotes() { return notes; }
}
