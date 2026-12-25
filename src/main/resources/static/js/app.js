const state = { user: null, csrf: null, cars: [], inventory: [], toastTimer: null, editingCar: null, estimateSequence: 0 };
const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];

function escapeHtml(value) {
	return String(value ?? "").replace(/[&<>"']/g, character => ({
		"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
	})[character]);
}

function safeImageUrl(value) {
	try {
		const url = new URL(value);
		return ["http:", "https:"].includes(url.protocol) ? url.href : "";
	} catch {
		return "";
	}
}

function notify(message, error = false) {
	const toast = $("#toast");
	toast.textContent = message;
	toast.classList.toggle("error", error);
	toast.classList.add("show");
	clearTimeout(state.toastTimer);
	state.toastTimer = setTimeout(() => toast.classList.remove("show"), 3800);
}

async function api(path, options = {}) {
	const headers = new Headers(options.headers || {});
	if (options.body && !(options.body instanceof FormData)) {
		headers.set("Content-Type", "application/json");
	}
	if (options.method && !["GET", "HEAD", "OPTIONS"].includes(options.method.toUpperCase()) && state.csrf) {
		headers.set("X-CSRF-TOKEN", state.csrf);
	}
	const response = await fetch(path, { ...options, headers, credentials: "same-origin" });
	const contentType = response.headers.get("content-type") || "";
	const payload = contentType.includes("application/json") ? await response.json() : null;
	if (!response.ok) {
		if (response.status === 401 && state.user) {
			state.user = null;
			updateAccount();
		}
		throw new Error(payload?.error || `Request failed (${response.status}).`);
	}
	return payload;
}

async function loadCsrf() {
	const result = await api("/api/auth/csrf");
	state.csrf = result.token;
}

function goTo(viewName) {
	$$(".view").forEach(view => view.classList.remove("active-view"));
	const target = $(`#${viewName}-view`);
	if (!target) return;
	target.classList.add("active-view");
	$$(".nav-link").forEach(link => link.classList.toggle("active", link.dataset.view === viewName));
	if (viewName === "bookings") loadBookings();
	if (viewName === "admin") loadAdmin();
	window.scrollTo({ top: 0, behavior: "smooth" });
}

function updateAccount() {
	$("#account-label").textContent = state.user ? `Hello, ${state.user.fullName.split(" ")[0]}` : "Your next drive starts here";
	$("#auth-button").hidden = Boolean(state.user);
	$("#logout-button").hidden = !state.user;
	$$(".signed-in-only").forEach(element => element.hidden = !state.user);
	$$(".admin-only").forEach(element => element.hidden = state.user?.role !== "ADMIN");
}

function datesToQuery(form) {
	const values = new FormData(form);
	return {
		pickup: values.get("pickup") || "",
		returning: values.get("returning") || ""
	};
}

function carCard(car, pickup, returning) {
	const imageUrl = safeImageUrl(car.imageUrl);
	const available = car.status === "AVAILABLE";
	const statusText = car.status === "MAINTENANCE" ? "In maintenance" : car.status === "RENTED" ? "Rented today" : "Available today";
	return `<article class="car-card">
		<div class="car-image">${imageUrl ? `<img loading="lazy" src="${escapeHtml(imageUrl)}" alt="${escapeHtml(`${car.brand} ${car.model}`)}">` : ""}
			<span class="car-category">${escapeHtml(car.category)}</span>
			<span class="car-status ${available ? "" : "unavailable"}">${statusText}</span>
		</div>
		<div class="car-info">
			<div class="car-title-row"><h3 class="car-title">${escapeHtml(car.brand)} ${escapeHtml(car.model)}</h3><span class="car-year">${escapeHtml(car.year)}</span></div>
			<div class="car-specs"><span>${escapeHtml(car.fuelType)}</span><span>${escapeHtml(car.transmission)}</span><span>${escapeHtml(car.seats)} seats</span><span>${escapeHtml(car.condition.toLowerCase().replaceAll("_", " "))} condition</span></div>
			<p class="car-description">${escapeHtml(car.description || "A great option for your next journey.")}</p>
			<div class="car-bottom"><div class="rate"><strong>$${escapeHtml(Number(car.dailyRate).toFixed(2))}</strong> <small>/ day</small></div>
				<button class="button button-primary book-car" data-id="${escapeHtml(car.id)}" data-pickup="${escapeHtml(pickup)}" data-return="${escapeHtml(returning)}">Reserve · demo pay <span>→</span></button>
			</div>
		</div>
	</article>`;
}

async function loadCars() {
	const form = $("#search-form");
	const values = new FormData(form);
	const params = new URLSearchParams();
	for (const [key, value] of values.entries()) {
		if (value) params.set(key, value);
	}
	$("#cars-grid").innerHTML = `<div class="muted">Loading the fleet…</div>`;
	try {
		if (!state.inventory.length) state.inventory = await api("/api/cars");
		state.cars = await api(`/api/cars?${params}`);
		const dates = datesToQuery(form);
		$("#fleet-count").textContent = `${state.cars.length} ${state.cars.length === 1 ? "car" : "cars"} in the fleet`;
		$("#cars-empty").hidden = state.cars.length !== 0;
		$("#cars-grid").innerHTML = state.cars.map(car => carCard(car, dates.pickup, dates.returning)).join("");
		fillFilterOptions(state.inventory);
	} catch (error) {
		$("#cars-grid").innerHTML = "";
		notify(error.message, true);
	}
}

function fillFilterOptions(inventory) {
	const brand = $("#search-form [name=brand]");
	const category = $("#search-form [name=category]");
	const fuel = $("#search-form [name=fuelType]");
	const previousBrand = brand.value;
	const previousCategory = category.value;
	const previousFuel = fuel.value;
	const brands = [...new Set(inventory.map(car => car.brand))].sort();
	const categories = [...new Set(inventory.map(car => car.category))].sort();
	const fuels = [...new Set(inventory.map(car => car.fuelType))].sort();
	brand.innerHTML = `<option value="">All brands</option>${brands.map(value => `<option>${escapeHtml(value)}</option>`).join("")}`;
	category.innerHTML = `<option value="">All categories</option>${categories.map(value => `<option>${escapeHtml(value)}</option>`).join("")}`;
	fuel.innerHTML = `<option value="">All fuel types</option>${fuels.map(value => `<option>${escapeHtml(value)}</option>`).join("")}`;
	brand.value = previousBrand;
	category.value = previousCategory;
	fuel.value = previousFuel;
}

function formatCurrency(amount) {
	return new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" }).format(amount);
}

function rentalDays(pickupDate, returnDate) {
	const [pickupYear, pickupMonth, pickupDay] = pickupDate.split("-").map(Number);
	const [returnYear, returnMonth, returnDay] = returnDate.split("-").map(Number);
	return (Date.UTC(returnYear, returnMonth - 1, returnDay) - Date.UTC(pickupYear, pickupMonth - 1, pickupDay))
		/ 86400000;
}

function setEstimateMessage(message, available = false) {
	$("#estimate-price").innerHTML = `<p class="estimate-message${available ? " available" : ""}">${escapeHtml(message)}</p>`;
	$("#confirm-reservation").disabled = true;
}

async function updateRentalEstimate() {
	const sequence = ++state.estimateSequence;
	const form = $("#booking-estimate-form");
	const carId = form.elements.carId.value;
	const pickupDate = form.elements.pickup.value;
	const returnDate = form.elements.returning.value;
	const car = state.inventory.find(item => String(item.id) === carId);
	$("#confirm-reservation").disabled = true;

	if (!car) {
		setEstimateMessage("Choose a car to see your estimate.");
		return;
	}
	if (!pickupDate || !returnDate) {
		setEstimateMessage("Choose both pickup and return dates.");
		return;
	}
	const today = localDateString();
	const days = rentalDays(pickupDate, returnDate);
	if (pickupDate < today || days <= 0) {
		setEstimateMessage("Choose a pickup date today or later and a return date after pickup.");
		return;
	}

	const dailyRate = Number(car.dailyRate);
	const dailyRateCents = Math.round(dailyRate * 100);
	const totalCents = dailyRateCents * days;
	$("#estimate-price").innerHTML = `
		<div class="estimate-price-row"><span>Daily rate</span><strong>${formatCurrency(dailyRate)} / day</strong></div>
		<div class="estimate-price-row"><span>Rental duration</span><strong>${days} ${days === 1 ? "day" : "days"}</strong></div>
		<div class="estimate-total"><span>Estimated total</span><strong>${formatCurrency(totalCents / 100)}</strong></div>
		<p class="estimate-message">Checking availability…</p>`;

	try {
		const params = new URLSearchParams({ carId, pickup: pickupDate, returning: returnDate });
		const availability = await api(`/api/cars/availability?${params}`);
		if (sequence !== state.estimateSequence) return;
		if (!availability.available) {
			$("#estimate-price .estimate-message").textContent = "This car is unavailable for those dates. Choose different dates or another car.";
			return;
		}
		$("#estimate-price .estimate-message").textContent = "Available for these dates. The server confirms the final price when you reserve.";
		$("#estimate-price .estimate-message").classList.add("available");
		$("#confirm-reservation").disabled = false;
	} catch (error) {
		if (sequence !== state.estimateSequence) return;
		setEstimateMessage(error.message || "Could not verify availability. Please try again.");
	}
}

async function reserveCar(button) {
	if (!state.user) {
		goTo("auth");
		notify("Sign in or create an account to book a car.");
		return;
	}
	const estimateDialog = $("#booking-estimate");
	const form = $("#booking-estimate-form");
	form.elements.carId.innerHTML = state.inventory.map(car =>
		`<option value="${escapeHtml(car.id)}">${escapeHtml(car.brand)} ${escapeHtml(car.model)} — ${formatCurrency(Number(car.dailyRate))}/day</option>`
	).join("");
	form.elements.carId.value = button.dataset.id;
	form.elements.pickup.value = button.dataset.pickup || localDateString();
	form.elements.returning.value = button.dataset.return || nextLocalDate(form.elements.pickup.value);
	form.elements.pickup.min = localDateString();
	form.elements.returning.min = nextLocalDate(form.elements.pickup.value);
	if (estimateDialog.showModal) estimateDialog.showModal();
	else estimateDialog.setAttribute("open", "");
	await updateRentalEstimate();
}

async function createReservation() {
	const form = $("#booking-estimate-form");
	const carId = form.elements.carId.value;
	const pickupDate = form.elements.pickup.value;
	const returnDate = form.elements.returning.value;
	const days = rentalDays(pickupDate, returnDate);
	if (!carId || pickupDate < localDateString() || days <= 0) {
		setEstimateMessage("Choose a car and valid pickup and return dates before continuing.");
		return;
	}
	if ($("#confirm-reservation").disabled) return;

	$("#confirm-reservation").disabled = true;
	try {
		const booking = await api("/api/bookings", {
			method: "POST",
			body: JSON.stringify({ carId: Number(carId), pickupDate, returnDate })
		});
		try {
			const payment = await api(`/api/bookings/${booking.id}/demo-payment`, { method: "POST" });
			$("#booking-estimate").close();
			notify(payment.notice);
			goTo("bookings");
		} catch (error) {
			$("#booking-estimate").close();
			notify("Booking created, but the test payment did not complete. You can retry it from booking history.", true);
			goTo("bookings");
		}
	} catch (error) {
		await updateRentalEstimate();
		notify(error.message, true);
	}
}

async function loadBookings() {
	try {
		const bookings = await api("/api/bookings");
		$("#bookings-list").innerHTML = bookings.length ? bookings.map(booking => {
			const status = booking.status.replaceAll("_", " ");
			const canCancel = booking.status !== "CANCELLED" && booking.pickupDate > new Date().toISOString().slice(0, 10);
			return `<article class="booking-card"><div><h3>${escapeHtml(booking.carName)} <span class="car-year">#${escapeHtml(booking.id)}</span></h3>
				<div class="booking-meta"><span>${escapeHtml(booking.pickupDate)} → ${escapeHtml(booking.returnDate)}</span><span>$${escapeHtml(Number(booking.totalPrice).toFixed(2))} total</span></div></div>
				<div class="booking-actions"><span class="status-pill ${booking.status === "CANCELLED" ? "cancelled" : ""}">${escapeHtml(status)}</span>
				${booking.status === "PENDING_PAYMENT" ? `<button class="text-button demo-payment" data-id="${escapeHtml(booking.id)}">Complete test payment (no real charge)</button>` : ""}
				${canCancel ? `<button class="text-button cancel-booking" data-id="${escapeHtml(booking.id)}">Cancel booking</button>` : ""}</div></article>`;
		}).join("") : `<div class="empty-state"><h3>No bookings yet</h3><p>Your next drive is just a few clicks away.</p><button class="button button-primary" data-view="browse">Explore the fleet</button></div>`;
	} catch (error) {
		notify(error.message, true);
	}
}

function carPayload(form) {
	const values = Object.fromEntries(new FormData(form));
	return {
		...values,
		year: Number(values.year),
		seats: Number(values.seats),
		dailyRate: Number(values.dailyRate),
		imageUrl: values.imageUrl || null,
		description: values.description || null
	};
}

async function loadAdmin() {
	if (state.user?.role !== "ADMIN") {
		goTo("browse");
		notify("Administrator access is required.", true);
		return;
	}
	try {
		const [dashboard, cars, bookings, customers, maintenance] = await Promise.all([
			api("/api/admin/dashboard"),
			api("/api/cars"),
			api("/api/admin/bookings"),
			api("/api/admin/customers"),
			api("/api/admin/maintenance")
		]);
		$("#dashboard-cards").innerHTML = [
			["Customers", dashboard.customers],
			["Active fleet", dashboard.cars],
			["Available today", dashboard.availableCars],
			["Rented today", dashboard.rentedCars],
			["Confirmed bookings", dashboard.activeBookings],
			["Confirmed revenue", `$${Number(dashboard.confirmedRevenue).toFixed(2)}`],
			["Maintenance records", dashboard.maintenanceRecords]
		].map(([label, value]) => `<article class="metric-card"><small>${escapeHtml(label)}</small><strong>${escapeHtml(value)}</strong></article>`).join("");
		$("#admin-cars").innerHTML = cars.map(car => `<div class="admin-row"><span><strong>${escapeHtml(car.brand)} ${escapeHtml(car.model)}</strong><small>${escapeHtml(car.category)} · ${escapeHtml(car.condition.toLowerCase().replaceAll("_", " "))} · $${escapeHtml(Number(car.dailyRate).toFixed(2))}/day · ${escapeHtml(car.licensePlate)} · ${escapeHtml(car.status.toLowerCase())}</small></span><span><select class="car-status-select" aria-label="Fleet status for ${escapeHtml(car.brand)} ${escapeHtml(car.model)}"><option value="AVAILABLE" ${car.status !== "MAINTENANCE" ? "selected" : ""}>Available</option><option value="MAINTENANCE" ${car.status === "MAINTENANCE" ? "selected" : ""}>Maintenance</option></select> <button class="text-button save-car-status" data-id="${escapeHtml(car.id)}">Update status</button> <button class="text-button edit-car" data-id="${escapeHtml(car.id)}">Edit</button> <button class="text-button delete-car" data-id="${escapeHtml(car.id)}">Remove</button></span></div>`).join("") || `<p class="muted">No cars in fleet yet.</p>`;
		$("#maintenance-form [name=carId]").innerHTML = `<option value="">Select a vehicle</option>${cars.map(car => `<option value="${escapeHtml(car.id)}">${escapeHtml(car.brand)} ${escapeHtml(car.model)} · ${escapeHtml(car.licensePlate)}</option>`).join("")}`;
		$("#maintenance-list").innerHTML = maintenance.map(record => `<div class="admin-row"><span><strong>${escapeHtml(record.carName)} · ${escapeHtml(record.serviceType)}</strong><small>${escapeHtml(record.startDate)} → ${escapeHtml(record.endDate)}${record.notes ? ` · ${escapeHtml(record.notes)}` : ""}</small></span><button class="text-button delete-maintenance" data-id="${escapeHtml(record.id)}">Remove</button></div>`).join("") || `<p class="muted">No maintenance scheduled.</p>`;
		$("#admin-bookings").innerHTML = table(["Booking", "Customer", "Car", "Dates", "Total", "Status", ""],
			bookings.map(item => [item.id, `${item.customerName} · ${item.customerEmail}`, item.carName,
				`${item.pickupDate} → ${item.returnDate}`, `$${Number(item.totalPrice).toFixed(2)}`, item.status.replaceAll("_", " "),
				item.status === "CANCELLED" ? "" : `<button class="text-button admin-cancel-booking" data-id="${escapeHtml(item.id)}">Cancel</button>`]));
		$("#customers-list").innerHTML = table(["Name", "Email", "Phone", "Status", "Joined", ""],
			customers.map(customer => [customer.fullName, customer.email, customer.phone || "—",
				customer.active ? "Active" : "Inactive", new Date(customer.createdAt).toLocaleDateString(),
				`<button class="text-button toggle-customer" data-id="${escapeHtml(customer.id)}" data-active="${customer.active}">${customer.active ? "Deactivate" : "Activate"}</button>`]));
		state.cars = cars;
		state.inventory = cars;
	} catch (error) {
		notify(error.message, true);
	}
}

function table(headings, rows) {
	if (!rows.length) return `<p class="muted">Nothing to display yet.</p>`;
	return `<table><thead><tr>${headings.map(heading => `<th>${escapeHtml(heading)}</th>`).join("")}</tr></thead><tbody>${rows.map(row =>
		`<tr>${row.map((cell, index) => `<td>${index === row.length - 1 && String(cell).includes("<button") ? cell : escapeHtml(cell)}</td>`).join("")}</tr>`
	).join("")}</tbody></table>`;
}

async function identifyUser() {
	try {
		state.user = await api("/api/auth/me");
	} catch {
		state.user = null;
	}
	updateAccount();
}

function setAuthMode(mode) {
	const register = mode === "register";
	$("#login-form").hidden = register;
	$("#register-form").hidden = !register;
	$$(".auth-tab").forEach(tab => tab.classList.toggle("active", tab.dataset.auth === mode));
}

function setMinimumDates() {
	const localToday = localDateString();
	$$('input[type="date"]').forEach(input => input.min = localToday);
	const pickup = $('#search-form [name="pickup"]');
	const returning = $('#search-form [name="returning"]');
	if (pickup && !pickup.value) pickup.value = localToday;
	if (returning) updateReturnDateMinimum(pickup, returning, localToday);
}

function localDateString() {
	const date = new Date();
	date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
	return date.toISOString().slice(0, 10);
}

function nextLocalDate(dateValue) {
	const date = new Date(`${dateValue}T12:00:00`);
	date.setDate(date.getDate() + 1);
	return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

function updateReturnDateMinimum(pickup, returning, fallbackDate) {
	const earliestReturn = nextLocalDate(pickup?.value || fallbackDate);
	returning.min = earliestReturn;
	if (!returning.value || returning.value < earliestReturn) {
		returning.value = earliestReturn;
	}
}

$('#search-form [name="pickup"]').addEventListener("change", () =>
	updateReturnDateMinimum($('#search-form [name="pickup"]'), $('#search-form [name="returning"]'), localDateString()));

$("#booking-estimate-form [name=carId]").addEventListener("change", updateRentalEstimate);
$("#booking-estimate-form [name=pickup]").addEventListener("change", () => {
	const form = $("#booking-estimate-form");
	updateReturnDateMinimum(form.elements.pickup, form.elements.returning, localDateString());
	updateRentalEstimate();
});
$("#booking-estimate-form [name=returning]").addEventListener("change", updateRentalEstimate);
$("#booking-estimate-form").addEventListener("submit", event => {
	event.preventDefault();
	createReservation();
});
$("#booking-estimate [data-estimate-close]").addEventListener("click", () => $("#booking-estimate").close());

document.addEventListener("click", async event => {
	const viewButton = event.target.closest("[data-view]");
	if (viewButton) {
		goTo(viewButton.dataset.view);
		return;
	}
	const authButton = event.target.closest("#auth-button");
	if (authButton) {
		goTo("auth");
		return;
	}
	if (event.target.closest("#logout-button")) {
		try {
			await api("/api/auth/logout", { method: "POST" });
			state.user = null;
			await loadCsrf();
			updateAccount();
			goTo("browse");
			notify("You have signed out.");
		} catch (error) { notify(error.message, true); }
		return;
	}
	const authTab = event.target.closest(".auth-tab");
	if (authTab) setAuthMode(authTab.dataset.auth);
	const reserve = event.target.closest(".book-car");
	if (reserve) await reserveCar(reserve);
	const demoPayment = event.target.closest(".demo-payment");
	if (demoPayment) {
		try {
			const payment = await api(`/api/bookings/${demoPayment.dataset.id}/demo-payment`, { method: "POST" });
			notify(payment.notice);
			await loadBookings();
		} catch (error) { notify(error.message, true); }
	}
	const cancel = event.target.closest(".cancel-booking");
	if (cancel && confirm("Cancel this booking?")) {
		try {
			await api(`/api/bookings/${cancel.dataset.id}/cancel`, { method: "POST" });
			notify("Booking cancelled.");
			await loadBookings();
		} catch (error) { notify(error.message, true); }
	}
	const adminCancel = event.target.closest(".admin-cancel-booking");
	if (adminCancel && confirm("Cancel this booking as an administrator?")) {
		try {
			await api(`/api/admin/bookings/${adminCancel.dataset.id}/cancel`, { method: "POST" });
			notify("Booking cancelled.");
			await loadAdmin();
		} catch (error) { notify(error.message, true); }
	}
	const removeCar = event.target.closest(".delete-car");
	if (removeCar && confirm("Remove this car from the public fleet? Existing bookings will be kept.")) {
		try {
			await api(`/api/admin/cars/${removeCar.dataset.id}`, { method: "DELETE" });
			notify("Car removed from the fleet.");
			await loadAdmin();
		} catch (error) { notify(error.message, true); }
	}
	const editCar = event.target.closest(".edit-car");
	if (editCar) {
		const car = state.cars.find(item => String(item.id) === editCar.dataset.id);
		if (car) {
			state.editingCar = car.id;
			const form = $("#car-form");
			for (const [key, value] of Object.entries(car)) {
				const input = form.elements.namedItem(key);
				if (input) input.value = value ?? "";
			}
			$("button[type=submit]", form).innerHTML = "Save car changes <span>✓</span>";
			form.scrollIntoView({ behavior: "smooth", block: "center" });
		}
	}
	const updateCarStatus = event.target.closest(".save-car-status");
	if (updateCarStatus) {
		const row = updateCarStatus.closest(".admin-row");
		const status = $(".car-status-select", row).value;
		try {
			await api(`/api/admin/cars/${updateCarStatus.dataset.id}/status`, {
				method: "PUT",
				body: JSON.stringify({ status })
			});
			notify(`Vehicle status updated to ${status.toLowerCase()}.`);
			await loadAdmin();
		} catch (error) { notify(error.message, true); }
	}
	const removeMaintenance = event.target.closest(".delete-maintenance");
	if (removeMaintenance && confirm("Remove this maintenance record?")) {
		try {
			await api(`/api/admin/maintenance/${removeMaintenance.dataset.id}`, { method: "DELETE" });
			notify("Maintenance record removed.");
			await loadAdmin();
		} catch (error) { notify(error.message, true); }
	}
	const toggleCustomer = event.target.closest(".toggle-customer");
	if (toggleCustomer && confirm(`${toggleCustomer.dataset.active === "true" ? "Deactivate" : "Activate"} this customer account?`)) {
		try {
			await api(`/api/admin/customers/${toggleCustomer.dataset.id}/status`, {
				method: "PUT",
				body: JSON.stringify({ active: toggleCustomer.dataset.active !== "true" })
			});
			notify("Customer account status updated.");
			await loadAdmin();
		} catch (error) { notify(error.message, true); }
	}
});

$("#search-form").addEventListener("submit", event => {
	event.preventDefault();
	loadCars();
});

$("#reset-search").addEventListener("click", () => {
	$("#search-form").reset();
	setMinimumDates();
	loadCars();
});

$("#login-form").addEventListener("submit", async event => {
	event.preventDefault();
	const values = Object.fromEntries(new FormData(event.currentTarget));
	try {
		state.user = await api("/api/auth/login", { method: "POST", body: JSON.stringify(values) });
		await loadCsrf();
		updateAccount();
		notify(`Welcome back, ${state.user.fullName.split(" ")[0]}.`);
		goTo(state.user.role === "ADMIN" ? "admin" : "browse");
	} catch (error) { notify(error.message, true); }
});

$("#register-form").addEventListener("submit", async event => {
	event.preventDefault();
	const form = event.currentTarget;
	const values = Object.fromEntries(new FormData(form));
	try {
		await api("/api/auth/register", { method: "POST", body: JSON.stringify(values) });
		notify("Account created. Sign in to continue.");
		$("#login-form [name=email]").value = values.email;
		form.reset();
		setAuthMode("login");
	} catch (error) { notify(error.message, true); }
});

$("#car-form").addEventListener("submit", async event => {
	event.preventDefault();
	const form = event.currentTarget;
	try {
		const method = state.editingCar ? "PUT" : "POST";
		const path = state.editingCar ? `/api/admin/cars/${state.editingCar}` : "/api/admin/cars";
		await api(path, { method, body: JSON.stringify(carPayload(form)) });
		state.editingCar = null;
		form.reset();
		$("button[type=submit]", form).innerHTML = "Add car to fleet <span>+</span>";
		notify(method === "POST" ? "Car added to the fleet." : "Car details updated.");
		await loadAdmin();
	} catch (error) { notify(error.message, true); }
});

$("#maintenance-form").addEventListener("submit", async event => {
	event.preventDefault();
	const form = event.currentTarget;
	const values = Object.fromEntries(new FormData(form));
	values.carId = Number(values.carId);
	try {
		await api("/api/admin/maintenance", { method: "POST", body: JSON.stringify(values) });
		form.reset();
		notify("Maintenance record added.");
		await loadAdmin();
	} catch (error) { notify(error.message, true); }
});

async function start() {
	setMinimumDates();
	try {
		await loadCsrf();
		await identifyUser();
		await loadCars();
	} catch (error) {
		notify(error.message, true);
	}
}

start();
