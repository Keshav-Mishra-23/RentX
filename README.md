# RentX — Smart Car Rental & Fleet Management

RentX is a Java 17 and Spring Boot car-rental demo. It includes a responsive browser interface and a REST API for customer accounts, vehicle inventory, date-based bookings, fleet maintenance, administrator tools, and test-only payments.

## Requirements

- Java 17
- MySQL 8 or compatible
- The Maven wrapper included in this project (no separate Maven installation required)

## Configure MySQL

The app does not use a built-in database password. If MySQL provisioning has not yet been completed, the one-time setup script prompts privately for the MySQL root password and creates only missing RentX resources. It never drops or replaces an existing schema or account. Do not run this again when the `rentx` database and `rentx_app` account are already provisioned:

```powershell
.\scripts\setup-and-run-mysql.ps1
```

### Save credentials once and start RentX

For an already-provisioned database, save the existing application credential once. The script asks for the `rentx_app` password through a hidden prompt, verifies database access without using root, then stores it encrypted with Windows DPAPI for the current Windows user. The credential file is outside the repository at `%APPDATA%\RentX\mysql-credentials.xml` and has a current-user-only Windows ACL. It does not change the account, password, grants, or database.

```powershell
.\scripts\save-rentx-credentials.ps1
```

For subsequent runs, start the app without a root password or credential prompt:

```powershell
.\scripts\start-rentx.ps1
```

The start script verifies the MySQL JDBC URL in the application log, checks HTTP 200 from `/api/health` and `/api/cars`, and leaves the application running. Credentials are passed through the child process environment, not command-line arguments or logs. The encrypted file can only be decrypted by the same Windows user on the same machine; rerun the one-time save script if the Windows profile or machine changes. The app requires `RENTX_DB_USERNAME` and `RENTX_DB_PASSWORD`; there is no fallback to the MySQL `root` account, a blank password, or automatic database creation. Hibernate's local default is `update`; for production set `RENTX_DDL_AUTO=validate` and manage schema changes with a migration process.

## Deploy on Render with TiDB Cloud

Create a Render **Web Service** from this repository and select **Docker** as the runtime. Keep the Dockerfile path as `./Dockerfile` and the Docker build context as the repository root; no separate start command is needed. The image listens on Render's `PORT` (defaulting to `10000`) and activates the `render` Spring profile. That profile requires `RENTX_DB_URL` and enforces MySQL TLS certificate and hostname verification (`sslMode=VERIFY_IDENTITY`); the local MySQL URL and settings remain unchanged.

In the Render service's **Environment** settings, add:

| Variable | Value |
|---|---|
| `RENTX_DB_URL` | TiDB JDBC URL, for example `jdbc:mysql://<TiDB-host>:4000/<database>?sslMode=VERIFY_IDENTITY&serverTimezone=UTC` |
| `RENTX_DB_USERNAME` | TiDB database username |
| `RENTX_DB_PASSWORD` | TiDB database password; mark it secret |
| `RENTX_DDL_AUTO` | `update` for initial table creation on a fresh database; use `validate` only after managing schema creation and changes separately |

Use the host, database name, and username shown by TiDB Cloud's connection details. Keep the password in Render's environment settings, not in GitHub or this repository. Ensure the TiDB cluster's network access settings permit connections from Render. Render supplies `PORT`; do not hardcode a different port.

## Start the application

From the Maven project directory (`rentx`):

```powershell
.\mvnw.cmd spring-boot:run
```

Open:

- Web app: <http://localhost:8080/>
- Health check: <http://localhost:8080/api/health>
- Public car inventory: <http://localhost:8080/api/cars>

The first startup creates sample fleet records when the database has no cars. Registration creates customer accounts; passwords are stored as BCrypt hashes. The local demo has no default administrator. To provision one, set these values before startup:

```powershell
$env:RENTX_ADMIN_EMAIL = "admin@example.com"
$env:RENTX_ADMIN_PASSWORD = "use-a-unique-password-at-least-12-characters"
```

The admin account is created only when the matching email is not already registered. The app will not silently promote an existing customer. Do not use a sample or shared password on an internet-facing deployment.

## Features

- Customer registration, sign-in/sign-out, and account-scoped booking history.
- Public car search with brand/model text search, category, fuel type, price, and date filters.
- Date-aware availability checks against active reservations and maintenance windows.
- Server-calculated rental totals (daily rate multiplied by nights), with per-vehicle locking and overlap checks.
- Future bookings can be cancelled by their owner; administrators can cancel bookings.
- Admin-only car create/edit/retire actions, customer list and account activation controls, booking management, fleet metrics, vehicle condition tracking, and maintenance scheduling.
- Clearly labeled demo payments: they record a test approval and do **not** charge money or integrate a real payment gateway.

Rental return dates are exclusive: a pickup on the 10th and return on the 12th is a two-day rental. Car removal is a soft retirement so existing booking records remain intact.

## API overview

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/health` | Public |
| `GET` | `/api/cars` | Public; supports `q`, `brand`, `category`, `fuelType`, `minPrice`, `maxPrice`, `pickup`, and `returning` |
| `GET` | `/api/cars/{id}` | Public |
| `GET` | `/api/cars/availability?carId=1&pickup=YYYY-MM-DD&returning=YYYY-MM-DD` | Public |
| `GET` | `/api/auth/csrf` | Public; fetch a CSRF token before sending a state-changing request |
| `POST` | `/api/auth/register`, `/api/auth/login` | Public |
| `GET` | `/api/auth/me`, `/api/bookings` | Signed-in customer |
| `POST` | `/api/bookings`, `/api/bookings/{id}/demo-payment`, `/api/bookings/{id}/cancel` | Signed-in customer |
| `POST`, `PUT`, `DELETE` | `/api/admin/cars...` | Admin |
| `PUT` | `/api/admin/customers/{id}/status` | Admin; activate/deactivate a customer account |
| `GET`, `POST`, `DELETE` | `/api/admin/...` | Admin |

Authentication uses an HTTP-only session cookie and Spring Security CSRF protection. The browser app handles the CSRF token automatically. API clients should first call `/api/auth/csrf` and submit the returned token in the returned header name for every `POST`, `PUT`, or `DELETE`.

## Tests

The test suite uses an isolated in-memory H2 database and does not need MySQL credentials:

```powershell
.\mvnw.cmd test
```

The running application itself uses MySQL. A real payment gateway, deployment account/hosting, TLS, and production database migrations are not configured by this demo.

## Architecture

The application is a single Spring Boot service. Static HTML, CSS, and JavaScript live under `src/main/resources/static`. REST controllers handle HTTP, services contain business rules, Spring Data JPA repositories access the relational database, and domain entities represent users, cars, bookings, demo payments, and maintenance. Spring Security protects the session-based API.
