$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$credentialFile = Join-Path $env:APPDATA "RentX\mysql-credentials.xml"
$port = 8080
$applicationProcess = $null
$verified = $false
$password = $null

try {
	if (-not (Test-Path -LiteralPath $credentialFile -PathType Leaf)) {
		throw "RentX database credentials are not saved for this Windows user. Run .\scripts\save-rentx-credentials.ps1 once."
	}

	[xml]$credentials = Get-Content -LiteralPath $credentialFile -Raw
	if ($credentials.RentXCredentials.Username -ne "rentx_app" -or
		$credentials.RentXCredentials.DatabaseUrl -notlike "jdbc:mysql://localhost:3306/rentx*") {
		throw "The saved RentX credential file is invalid. Run .\scripts\save-rentx-credentials.ps1 to replace it."
	}

	$securePassword = ConvertTo-SecureString -String $credentials.RentXCredentials.EncryptedPassword
	$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
	try {
		$password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
	}
	finally {
		[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
		$securePassword.Dispose()
	}
	if ([string]::IsNullOrEmpty($password)) {
		throw "The saved rentx_app credential could not be decrypted for this Windows user."
	}

	if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
		throw "Port $port is already in use. No process was stopped."
	}

	$env:RENTX_DB_URL = $credentials.RentXCredentials.DatabaseUrl.Replace("&amp;", "&")
	$env:RENTX_DB_USERNAME = "rentx_app"
	$env:RENTX_DB_PASSWORD = $password
	$stdoutLog = Join-Path $projectRoot "target\rentx-mysql-startup.log"
	$stderrLog = Join-Path $projectRoot "target\rentx-mysql-startup-error.log"

	$applicationProcess = Start-Process -FilePath (Join-Path $projectRoot "mvnw.cmd") `
		-ArgumentList @("spring-boot:run") -WorkingDirectory $projectRoot `
		-RedirectStandardOutput $stdoutLog -RedirectStandardError $stderrLog -PassThru
	Remove-Item Env:RENTX_DB_PASSWORD
	$password = $null

	$healthPassed = $false
	$carsPassed = $false
	$mysqlLogPassed = $false
	for ($attempt = 0; $attempt -lt 90; $attempt++) {
		if ($applicationProcess.HasExited) {
			throw "RentX exited during startup. Review target\rentx-mysql-startup.log; credentials are not included in this error."
		}

		if (-not $healthPassed) {
			try {
				$healthResponse = Invoke-WebRequest -Uri "http://localhost:$port/api/health" -TimeoutSec 2
				$healthBody = $healthResponse.Content | ConvertFrom-Json
				$healthPassed = $healthResponse.StatusCode -eq 200 -and
					$healthBody.status -eq "UP" -and $healthBody.application -eq "RentX"
			}
			catch {}
		}
		if (-not $carsPassed) {
			try {
				$carsResponse = Invoke-WebRequest -Uri "http://localhost:$port/api/cars" -TimeoutSec 2
				$carsPassed = $carsResponse.StatusCode -eq 200
			}
			catch {}
		}
		if (-not $mysqlLogPassed -and (Test-Path -LiteralPath $stdoutLog)) {
			$mysqlLogPassed = Select-String -Path $stdoutLog -Pattern "Database JDBC URL \[jdbc:mysql://localhost:3306/rentx" -Quiet
		}
		if ($healthPassed -and $carsPassed -and $mysqlLogPassed) {
			$verified = $true
			break
		}
		Start-Sleep -Seconds 2
	}

	if (-not $healthPassed -or -not $carsPassed -or -not $mysqlLogPassed) {
		throw "Runtime verification failed. Health=$healthPassed; Cars=$carsPassed; MySQL JDBC log=$mysqlLogPassed. Review target\rentx-mysql-startup.log."
	}

	Write-Host "PASS: MySQL JDBC connection confirmed in application logs."
	Write-Host "PASS: GET /api/health returned HTTP 200."
	Write-Host "PASS: GET /api/cars returned HTTP 200."
	Write-Host "RentX frontend: http://localhost:$port/"
	Write-Host "RentX is running (launcher PID $($applicationProcess.Id)); this script leaves it running."
}
finally {
	Remove-Item Env:RENTX_DB_PASSWORD -ErrorAction SilentlyContinue
	$env:RENTX_DB_USERNAME = $null
	$env:RENTX_DB_URL = $null
	$password = $null
	if ($applicationProcess -and -not $verified -and -not $applicationProcess.HasExited) {
		Stop-Process -Id $applicationProcess.Id -ErrorAction SilentlyContinue
	}
}
