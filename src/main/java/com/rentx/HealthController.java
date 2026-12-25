package com.rentx;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

	@GetMapping("/api/health")
	public Map<String, String> health() {
		return Map.of(
				"status", "UP",
				"application", "RentX",
				"message", "RentX backend is running successfully");
	}
}
