package com.rentx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.jpa.repository.Query;

import com.rentx.domain.UserAccount;
import com.rentx.domain.UserRole;
import com.rentx.repository.CarRepository;
import com.rentx.repository.UserAccountRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RentxApplicationTests {
	@Value("${local.server.port}")
	private int port;

	@Autowired
	private UserAccountRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void contextLoads() {
	}

	@Test
	void carLockQueryUsesTiDbCompatibleForUpdateSyntax() throws Exception {
		Query query = CarRepository.class.getMethod("findActiveForUpdate", Long.class)
				.getAnnotation(Query.class);

		assertTrue(query.nativeQuery());
		assertEquals("select * from cars where id = :id and active = true for update",
				query.value().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim());
	}

	@Test
	void healthEndpointReturnsUpStatus() throws Exception {
		HttpResponse<String> response = http.send(HttpRequest.newBuilder(
				URI.create("http://localhost:" + port + "/api/health")).GET().build(),
				HttpResponse.BodyHandlers.ofString());

		assertEquals(200, response.statusCode());
		assertTrue(response.body().contains("\"status\":\"UP\""));
		assertTrue(response.body().contains("\"application\":\"RentX\""));
	}

	@Test
	void carInventoryReturnsSeededCars() throws Exception {
		HttpResponse<String> response = http.send(HttpRequest.newBuilder(
				URI.create("http://localhost:" + port + "/api/cars")).GET().build(),
				HttpResponse.BodyHandlers.ofString());

		assertEquals(200, response.statusCode());
		assertTrue(response.body().contains("\"brand\":\"Toyota\""));
		assertTrue(response.body().contains("\"dailyRate\":68.00"));

		HttpResponse<String> filtered = send("GET", "/api/cars?brand=Honda&minPrice=80&maxPrice=90",
				null, null, null);
		assertEquals(200, filtered.statusCode());
		assertTrue(filtered.body().contains("\"brand\":\"Honda\""));
		assertFalse(filtered.body().contains("\"brand\":\"Toyota\""));
	}

	@Test
	void fleetSearchUsesFuelAndDailyBudget() throws Exception {
		HttpResponse<String> match = send("GET", "/api/cars?fuelType=Hybrid&maxPrice=68", null, null, null);
		assertEquals(200, match.statusCode());
		assertTrue(match.body().contains("\"model\":\"Camry\""));
		assertFalse(match.body().contains("\"model\":\"CR-V\""));

		HttpResponse<String> overBudget = send("GET", "/api/cars?fuelType=Hybrid&maxPrice=67", null, null, null);
		assertEquals(200, overBudget.statusCode());
		assertEquals("[]", overBudget.body());
	}

	@Test
	void fleetSearchRejectsIncompleteDatesAndReversedPrices() throws Exception {
		String pickup = LocalDate.now().plusDays(10).toString();
		assertEquals(400, send("GET", "/api/cars?pickup=" + pickup, null, null, null).statusCode());
		assertEquals(400, send("GET", "/api/cars?minPrice=90&maxPrice=80", null, null, null).statusCode());
	}

	@Test
	void customerCanRegisterBookAndUseDemoPaymentButCannotOverlapBookings() throws Exception {
		HttpResponse<String> csrfResponse = send("GET", "/api/auth/csrf", null, null, null);
		assertEquals(200, csrfResponse.statusCode());
		String cookie = sessionCookie(csrfResponse, null);
		String csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");

		String email = "customer-" + UUID.randomUUID() + "@example.test";
		HttpResponse<String> registration = send("POST", "/api/auth/register",
				"{\"fullName\":\"Demo Customer\",\"email\":\"" + email + "\",\"password\":\"rentx-demo-pass\"}",
				cookie, csrf);
		assertEquals(200, registration.statusCode(), registration.body());
		assertFalse(registration.body().contains("password"));
		cookie = sessionCookie(registration, cookie);

		HttpResponse<String> login = send("POST", "/api/auth/login",
				"{\"email\":\"" + email + "\",\"password\":\"rentx-demo-pass\"}", cookie, csrf);
		assertEquals(200, login.statusCode(), login.body());
		cookie = sessionCookie(login, cookie);
		csrfResponse = send("GET", "/api/auth/csrf", null, cookie, null);
		cookie = sessionCookie(csrfResponse, cookie);
		csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");

		HttpResponse<String> inventory = send("GET", "/api/cars", null, cookie, null);
		long carId = Long.parseLong(capture(inventory.body(), "\"id\":(\\d+)"));
		BigDecimal dailyRate = new BigDecimal(capture(inventory.body(), "\"dailyRate\":([0-9.]+)"));
		LocalDate pickup = LocalDate.now().plusDays(2);
		LocalDate returning = pickup.plusDays(2);
		String bookingRequest = "{\"carId\":" + carId + ",\"pickupDate\":\"" + pickup
				+ "\",\"returnDate\":\"" + returning + "\"}";
		String invalidDateRequest = "{\"carId\":" + carId + ",\"pickupDate\":\"" + pickup
				+ "\",\"returnDate\":\"" + pickup + "\"}";
		assertEquals(400, send("POST", "/api/bookings", invalidDateRequest, cookie, csrf).statusCode());
		HttpResponse<String> booking = send("POST", "/api/bookings", bookingRequest, cookie, csrf);
		assertEquals(201, booking.statusCode(), booking.body());
		long bookingId = Long.parseLong(capture(booking.body(), "\"id\":(\\d+)"));
		assertEquals(dailyRate.multiply(BigDecimal.valueOf(2)),
				new BigDecimal(capture(booking.body(), "\"totalPrice\":([0-9.]+)")));

		HttpResponse<String> overlap = send("POST", "/api/bookings", bookingRequest, cookie, csrf);
		assertEquals(409, overlap.statusCode());
		HttpResponse<String> unavailable = send("GET", "/api/cars/availability?carId=" + carId + "&pickup="
				+ pickup + "&returning=" + returning, null, cookie, null);
		assertEquals(200, unavailable.statusCode());
		assertTrue(unavailable.body().contains("\"available\":false"));

		HttpResponse<String> ownHistory = send("GET", "/api/bookings", null, cookie, null);
		assertEquals(200, ownHistory.statusCode());
		assertTrue(ownHistory.body().contains("\"id\":" + bookingId));

		String otherEmail = "customer-" + UUID.randomUUID() + "@example.test";
		HttpResponse<String> otherRegistration = send("POST", "/api/auth/register",
				"{\"fullName\":\"Other Customer\",\"email\":\"" + otherEmail
						+ "\",\"password\":\"rentx-demo-pass\"}", cookie, csrf);
		assertEquals(200, otherRegistration.statusCode(), otherRegistration.body());
		HttpResponse<String> otherLogin = send("POST", "/api/auth/login",
				"{\"email\":\"" + otherEmail + "\",\"password\":\"rentx-demo-pass\"}", cookie, csrf);
		assertEquals(200, otherLogin.statusCode(), otherLogin.body());
		cookie = sessionCookie(otherLogin, cookie);
		csrfResponse = send("GET", "/api/auth/csrf", null, cookie, null);
		cookie = sessionCookie(csrfResponse, cookie);
		csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");
		HttpResponse<String> otherHistory = send("GET", "/api/bookings", null, cookie, null);
		assertEquals(200, otherHistory.statusCode());
		assertFalse(otherHistory.body().contains("\"id\":" + bookingId));
		assertEquals(403, send("POST", "/api/bookings/" + bookingId + "/demo-payment",
				"{}", cookie, csrf).statusCode());
		assertEquals(403, send("POST", "/api/bookings/" + bookingId + "/cancel",
				null, cookie, csrf).statusCode());

		HttpResponse<String> ownerLogin = send("POST", "/api/auth/login",
				"{\"email\":\"" + email + "\",\"password\":\"rentx-demo-pass\"}", cookie, csrf);
		assertEquals(200, ownerLogin.statusCode(), ownerLogin.body());
		cookie = sessionCookie(ownerLogin, cookie);
		csrfResponse = send("GET", "/api/auth/csrf", null, cookie, null);
		cookie = sessionCookie(csrfResponse, cookie);
		csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");

		HttpResponse<String> payment = send("POST", "/api/bookings/" + bookingId + "/demo-payment",
				"{}", cookie, csrf);
		assertEquals(200, payment.statusCode(), payment.body());
		assertTrue(payment.body().contains("\"demo\":true"));
		assertTrue(payment.body().contains("no real money was charged"));

		HttpResponse<String> cancellation = send("POST", "/api/bookings/" + bookingId + "/cancel",
				null, cookie, csrf);
		assertEquals(200, cancellation.statusCode(), cancellation.body());
		assertTrue(cancellation.body().contains("\"status\":\"CANCELLED\""));
		HttpResponse<String> availableAfterCancellation = send("GET",
				"/api/cars/availability?carId=" + carId + "&pickup=" + pickup + "&returning=" + returning,
				null, cookie, null);
		assertEquals(200, availableAfterCancellation.statusCode());
		assertTrue(availableAfterCancellation.body().contains("\"available\":true"));
	}

	@Test
	void adminCanManageFleetMaintenanceBookingsAndDashboardWhileCustomersAreDenied() throws Exception {
		String suffix = UUID.randomUUID().toString().replace("-", "");
		String customerEmail = "admin-audit-customer-" + suffix + "@example.test";
		String adminEmail = "admin-audit-" + suffix + "@example.test";
		users.save(new UserAccount("Audit Administrator", adminEmail,
				passwordEncoder.encode("admin-audit-password"), null, UserRole.ADMIN));

		HttpResponse<String> anonymousDashboard = send("GET", "/api/admin/dashboard", null, null, null);
		assertEquals(401, anonymousDashboard.statusCode());

		HttpResponse<String> csrfResponse = send("GET", "/api/auth/csrf", null, null, null);
		String customerCookie = sessionCookie(csrfResponse, null);
		String csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");
		HttpResponse<String> registration = send("POST", "/api/auth/register",
				"{\"fullName\":\"Audit Customer\",\"email\":\"" + customerEmail
						+ "\",\"password\":\"rentx-demo-pass\"}", customerCookie, csrf);
		assertEquals(200, registration.statusCode(), registration.body());
		customerCookie = sessionCookie(registration, customerCookie);
		HttpResponse<String> customerLogin = send("POST", "/api/auth/login",
				"{\"email\":\"" + customerEmail + "\",\"password\":\"rentx-demo-pass\"}",
				customerCookie, csrf);
		assertEquals(200, customerLogin.statusCode(), customerLogin.body());
		customerCookie = sessionCookie(customerLogin, customerCookie);
		csrfResponse = send("GET", "/api/auth/csrf", null, customerCookie, null);
		customerCookie = sessionCookie(csrfResponse, customerCookie);
		csrf = capture(csrfResponse.body(), "\"token\":\"([^\"]+)\"");
		assertEquals(403, send("GET", "/api/admin/dashboard", null, customerCookie, null).statusCode());
		assertEquals(403, send("GET", "/api/admin/bookings", null, customerCookie, null).statusCode());

		HttpResponse<String> inventory = send("GET", "/api/cars", null, customerCookie, null);
		long existingCarId = Long.parseLong(capture(inventory.body(), "\"id\":(\\d+)"));
		LocalDate bookingPickup = LocalDate.now().plusDays(60);
		String customerBooking = "{\"carId\":" + existingCarId + ",\"pickupDate\":\"" + bookingPickup
				+ "\",\"returnDate\":\"" + bookingPickup.plusDays(2) + "\"}";
		assertEquals(201, send("POST", "/api/bookings", customerBooking, customerCookie, csrf).statusCode());

		HttpResponse<String> adminCsrfResponse = send("GET", "/api/auth/csrf", null, null, null);
		String adminCookie = sessionCookie(adminCsrfResponse, null);
		String adminCsrf = capture(adminCsrfResponse.body(), "\"token\":\"([^\"]+)\"");
		HttpResponse<String> adminLogin = send("POST", "/api/auth/login",
				"{\"email\":\"" + adminEmail + "\",\"password\":\"admin-audit-password\"}",
				adminCookie, adminCsrf);
		assertEquals(200, adminLogin.statusCode(), adminLogin.body());
		adminCookie = sessionCookie(adminLogin, adminCookie);
		adminCsrfResponse = send("GET", "/api/auth/csrf", null, adminCookie, null);
		adminCookie = sessionCookie(adminCsrfResponse, adminCookie);
		adminCsrf = capture(adminCsrfResponse.body(), "\"token\":\"([^\"]+)\"");

		HttpResponse<String> dashboardBefore = send("GET", "/api/admin/dashboard", null, adminCookie, null);
		assertEquals(200, dashboardBefore.statusCode());
		assertTrue(dashboardBefore.body().contains("\"customers\":"));
		assertTrue(dashboardBefore.body().contains("\"availableCars\":"));
		assertTrue(dashboardBefore.body().contains("\"rentedCars\":"));
		assertTrue(dashboardBefore.body().contains("\"activeBookings\":"));
		assertTrue(dashboardBefore.body().contains("\"confirmedRevenue\":"));
		assertTrue(send("GET", "/api/admin/bookings", null, adminCookie, null).body().contains(customerEmail));

		String plate = "AUD-" + suffix.substring(0, 8).toUpperCase();
		String carRequest = "{\"brand\":\"Audit\",\"model\":\"Fleet\",\"year\":2024,\"category\":\"Sedan\","
				+ "\"fuelType\":\"Hybrid\",\"transmission\":\"Automatic\",\"seats\":5,\"dailyRate\":71.25,"
				+ "\"licensePlate\":\"" + plate + "\",\"imageUrl\":null,\"description\":\"H2 admin audit\","
				+ "\"condition\":\"GOOD\"}";
		HttpResponse<String> createCar = send("POST", "/api/admin/cars", carRequest, adminCookie, adminCsrf);
		assertEquals(201, createCar.statusCode(), createCar.body());
		long newCarId = Long.parseLong(capture(createCar.body(), "\"id\":(\\d+)"));
		HttpResponse<String> dashboardAfterCreate = send("GET", "/api/admin/dashboard", null, adminCookie, null);
		assertEquals(longValue(dashboardBefore.body(), "cars") + 1,
				longValue(dashboardAfterCreate.body(), "cars"));

		String editedCarRequest = carRequest.replace("\"model\":\"Fleet\"", "\"model\":\"Fleet Updated\"")
				.replace("\"dailyRate\":71.25", "\"dailyRate\":88.50")
				.replace("\"condition\":\"GOOD\"", "\"condition\":\"NEEDS_REPAIR\"");
		HttpResponse<String> editedCar = send("PUT", "/api/admin/cars/" + newCarId,
				editedCarRequest, adminCookie, adminCsrf);
		assertEquals(200, editedCar.statusCode(), editedCar.body());
		assertTrue(editedCar.body().contains("\"model\":\"Fleet Updated\""));
		assertTrue(editedCar.body().contains("\"dailyRate\":88.50"));
		assertTrue(editedCar.body().contains("\"condition\":\"NEEDS_REPAIR\""));

		HttpResponse<String> maintenanceStatus = send("PUT", "/api/admin/cars/" + newCarId + "/status",
				"{\"status\":\"MAINTENANCE\"}", adminCookie, adminCsrf);
		assertEquals(200, maintenanceStatus.statusCode());
		assertTrue(maintenanceStatus.body().contains("\"status\":\"MAINTENANCE\""));
		LocalDate statusCheckPickup = LocalDate.now().plusDays(20);
		HttpResponse<String> unavailableStatus = send("GET", "/api/cars/availability?carId=" + newCarId
				+ "&pickup=" + statusCheckPickup + "&returning=" + statusCheckPickup.plusDays(2),
				null, adminCookie, null);
		assertTrue(unavailableStatus.body().contains("\"available\":false"));
		assertEquals(400, send("PUT", "/api/admin/cars/" + newCarId + "/status",
				"{\"status\":\"RENTED\"}", adminCookie, adminCsrf).statusCode());
		assertEquals(200, send("PUT", "/api/admin/cars/" + newCarId + "/status",
				"{\"status\":\"AVAILABLE\"}", adminCookie, adminCsrf).statusCode());

		LocalDate serviceStart = LocalDate.now().plusDays(100);
		String maintenanceRequest = "{\"carId\":" + newCarId + ",\"serviceType\":\"Scheduled inspection\","
				+ "\"startDate\":\"" + serviceStart + "\",\"endDate\":\"" + serviceStart.plusDays(3)
				+ "\",\"notes\":\"Admin workflow test\"}";
		HttpResponse<String> maintenance = send("POST", "/api/admin/maintenance",
				maintenanceRequest, adminCookie, adminCsrf);
		assertEquals(201, maintenance.statusCode(), maintenance.body());
		long maintenanceId = Long.parseLong(capture(maintenance.body(), "\"id\":(\\d+)"));
		assertTrue(send("GET", "/api/admin/maintenance", null, adminCookie, null).body()
				.contains("Scheduled inspection"));
		assertEquals(409, send("POST", "/api/admin/maintenance", maintenanceRequest,
				adminCookie, adminCsrf).statusCode());
		HttpResponse<String> dashboardAfterMaintenance = send("GET", "/api/admin/dashboard", null, adminCookie, null);
		assertEquals(1, longValue(dashboardAfterMaintenance.body(), "maintenanceRecords"));
		assertEquals(204, send("DELETE", "/api/admin/maintenance/" + maintenanceId,
				null, adminCookie, adminCsrf).statusCode());

		assertEquals(204, send("DELETE", "/api/admin/cars/" + newCarId, null, adminCookie, adminCsrf).statusCode());
		assertEquals(404, send("GET", "/api/cars/" + newCarId, null, adminCookie, null).statusCode());
		assertEquals(longValue(dashboardBefore.body(), "cars"),
				longValue(send("GET", "/api/admin/dashboard", null, adminCookie, null).body(), "cars"));
	}

	private HttpResponse<String> send(String method, String path, String body, String cookie, String csrf)
			throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
		if (cookie != null) request.header("Cookie", cookie);
		if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
		if (body == null) {
			request.method(method, HttpRequest.BodyPublishers.noBody());
		} else {
			request.header("Content-Type", "application/json");
			request.method(method, HttpRequest.BodyPublishers.ofString(body));
		}
		return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private String sessionCookie(HttpResponse<?> response, String previous) {
		return response.headers().allValues("set-cookie").stream()
				.filter(value -> value.startsWith("JSESSIONID="))
				.map(value -> value.substring(0, value.indexOf(';')))
				.findFirst().orElse(previous);
	}

	private String capture(String source, String regex) {
		Matcher matcher = Pattern.compile(regex).matcher(source);
		if (!matcher.find()) throw new AssertionError("Expected value was not found in response: " + source);
		return matcher.group(1);
	}

	private long longValue(String source, String field) {
		return Long.parseLong(capture(source, "\"" + field + "\":(\\d+)"));
	}
}
