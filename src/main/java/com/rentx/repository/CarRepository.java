package com.rentx.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentx.domain.Car;

public interface CarRepository extends JpaRepository<Car, Long> {
	List<Car> findAllByActiveTrueOrderByIdDesc();
	Optional<Car> findByIdAndActiveTrue(Long id);
	boolean existsByLicensePlateIgnoreCase(String licensePlate);

	@Query(value = "select * from cars where id = :id and active = true for update", nativeQuery = true)
	Optional<Car> findActiveForUpdate(@Param("id") Long id);
}
