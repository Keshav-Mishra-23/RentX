package com.rentx.config;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.rentx.domain.Car;
import com.rentx.domain.UserAccount;
import com.rentx.domain.UserRole;
import com.rentx.repository.CarRepository;
import com.rentx.repository.UserAccountRepository;

@Configuration
public class DemoDataInitializer {
	@Bean
	ApplicationRunner demoData(CarRepository cars, UserAccountRepository users, PasswordEncoder passwordEncoder,
			@Value("${RENTX_ADMIN_EMAIL:}") String adminEmail,
			@Value("${RENTX_ADMIN_PASSWORD:}") String adminPassword) {
		return args -> {
			if (cars.count() == 0) {
				cars.saveAll(List.of(
						new Car("Toyota", "Camry", 2024, "Sedan", "Hybrid", "Automatic", 5,
								new BigDecimal("68.00"), "RX-TOY-024",
								"https://images.unsplash.com/photo-1621007947382-bb3c3994e3fb?auto=format&fit=crop&w=1200&q=85",
								"Comfortable, efficient midsize sedan for city trips and long drives."),
						new Car("Honda", "CR-V", 2023, "SUV", "Petrol", "Automatic", 5,
								new BigDecimal("82.00"), "RX-HON-023",
								"https://images.unsplash.com/photo-1568844293986-8d0400bd4745?auto=format&fit=crop&w=1200&q=85",
								"Versatile SUV with generous cargo space for weekend travel."),
						new Car("Tesla", "Model 3", 2024, "Electric", "Electric", "Automatic", 5,
								new BigDecimal("95.00"), "RX-TES-024",
								"https://images.unsplash.com/photo-1560958089-b8a1929cea89?auto=format&fit=crop&w=1200&q=85",
								"Quiet all-electric sedan with a modern, minimalist cabin."),
						new Car("BMW", "3 Series", 2023, "Luxury", "Petrol", "Automatic", 5,
								new BigDecimal("125.00"), "RX-BMW-023",
								"https://images.unsplash.com/photo-1555215695-3004980ad54e?auto=format&fit=crop&w=1200&q=85",
								"Premium sedan combining a refined interior with responsive handling."),
						new Car("Ford", "Mustang", 2022, "Coupe", "Petrol", "Automatic", 4,
								new BigDecimal("145.00"), "RX-FOR-022",
								"https://images.unsplash.com/photo-1584345604476-8ec5e12e42dd?auto=format&fit=crop&w=1200&q=85",
								"Sporty coupe for a memorable weekend drive.")));
			}
			if (adminEmail.isBlank() != adminPassword.isBlank()) {
				throw new IllegalStateException("Set both RENTX_ADMIN_EMAIL and RENTX_ADMIN_PASSWORD to provision an admin.");
			}
			if (!adminEmail.isBlank()) {
				if (adminPassword.length() < 12 || adminPassword.length() > 72) {
					throw new IllegalStateException("RENTX_ADMIN_PASSWORD must be between 12 and 72 characters.");
				}
				String normalizedEmail = adminEmail.trim().toLowerCase();
				UserAccount existing = users.findByEmailIgnoreCase(normalizedEmail).orElse(null);
				if (existing == null) {
					users.save(new UserAccount("RentX Administrator", normalizedEmail,
							passwordEncoder.encode(adminPassword), null, UserRole.ADMIN));
				} else if (existing.getRole() != UserRole.ADMIN) {
					throw new IllegalStateException(
							"RENTX_ADMIN_EMAIL already belongs to a non-admin account; choose a different email.");
				}
			}
		};
	}
}
