$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$mysqlClient = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
$port = 8080
$appPassword = $null
$adminPassword = $null
$defaultsFile = $null
$appDefaultsFile = $null
$applicationProcess = $null
$applicationVerified = $false

function Convert-SecureStringToPlainText([System.Security.SecureString]$Value) {
	$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
	try {
		return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
	}
	finally {
		[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
	}
}

function ConvertTo-MySqlLiteral([string]$Value) {
	return "'" + $Value.Replace("\", "\\").Replace("'", "''") + "'"
}

function Invoke-MySqlAsRoot([string]$Sql, [string]$OptionFile) {
	if ([string]::IsNullOrWhiteSpace($OptionFile) -or -not (Test-Path -LiteralPath $OptionFile -PathType Leaf)) {
		throw "MySQL defaults file is missing or is not a file; refusing to run the MySQL client."
	}

	$startInfo = New-Object System.Diagnostics.ProcessStartInfo
	$startInfo.FileName = $mysqlClient
	$quotedOptionFile = '"' + $OptionFile.Replace('"', '\"') + '"'
	$startInfo.Arguments = "--defaults-extra-file=$quotedOptionFile --protocol=TCP --host=127.0.0.1 --port=3306 --batch --skip-column-names"
	$startInfo.WorkingDirectory = $projectRoot
	$startInfo.UseShellExecute = $false
	$startInfo.CreateNoWindow = $true
	$startInfo.RedirectStandardInput = $true
	$startInfo.RedirectStandardOutput = $true
	$startInfo.RedirectStandardError = $true

	$process = New-Object System.Diagnostics.Process
	$process.StartInfo = $startInfo
	if (-not $process.Start()) {
		throw "Could not start the MySQL command-line client."
	}

	$outputTask = $process.StandardOutput.ReadToEndAsync()
	$errorTask = $process.StandardError.ReadToEndAsync()
	$process.StandardInput.WriteLine($Sql)
	$process.StandardInput.Close()
	$process.WaitForExit()
	$output = $outputTask.Result.Trim()
	$errorOutput = $errorTask.Result.Trim()
	if ($process.ExitCode -ne 0) {
		throw "MySQL setup command failed (exit $($process.ExitCode)). $errorOutput"
	}
	return $output
}

function Get-MySqlResultLines([string]$Output) {
	return @($Output -split "\r?\n" | ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_.Length -gt 0 })
}

function Set-CurrentUserOnlyAcl([string]$Path) {
	$fileAcl = New-Object System.Security.AccessControl.FileSecurity
	$fileAcl.SetAccessRuleProtection($true, $false)
	$currentIdentity = [System.Security.Principal.WindowsIdentity]::GetCurrent()
	$fileAcl.SetOwner($currentIdentity.User)
	$accessRule = New-Object System.Security.AccessControl.FileSystemAccessRule(
		$currentIdentity.User,
		[System.Security.AccessControl.FileSystemRights]::FullControl,
		[System.Security.AccessControl.AccessControlType]::Allow)
	$fileAcl.AddAccessRule($accessRule)
	Set-Acl -LiteralPath $Path -AclObject $fileAcl
}

try {
	if (-not (Test-Path -LiteralPath $mysqlClient)) {
		throw "MySQL client not found at '$mysqlClient'. Install MySQL Server 8.0 or update the client path in this script."
	}

	$service = Get-Service -Name "MySQL80" -ErrorAction SilentlyContinue
	if (-not $service -or $service.Status -ne "Running") {
		throw "The MySQL80 service is not running. Start the service, then run this script again."
	}

	if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
		throw "Port $port is already in use. Stop the existing application yourself or change the port before continuing."
	}

	$adminSecure = Read-Host "Enter the MySQL root password (input is hidden)" -AsSecureString
	$adminPassword = Convert-SecureStringToPlainText $adminSecure
	if ($adminPassword -match "[`r`n]") {
		throw "The root password cannot contain a newline."
	}
	$adminSecure.Dispose()

	$defaultsFile = Join-Path $env:TEMP ("rentx-mysql-" + [Guid]::NewGuid().ToString("N") + ".cnf")
	$escapedRootPassword = $adminPassword.Replace("\", "\\").Replace('"', '\"')
	$optionContents = "[client]`r`nuser=root`r`npassword=`"$escapedRootPassword`"`r`nprotocol=TCP`r`nhost=127.0.0.1`r`nport=3306`r`n"
	[System.IO.File]::WriteAllText($defaultsFile, $optionContents, (New-Object System.Text.UTF8Encoding($false)))
	if (-not (Test-Path -LiteralPath $defaultsFile -PathType Leaf)) {
		throw "Could not create the temporary MySQL administrator defaults file."
	}
	Set-CurrentUserOnlyAcl $defaultsFile
	$adminPassword = $null

	$stateSql = @"
SELECT 'DATABASE_EXISTS', COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'rentx';
SELECT 'USER_EXISTS', COUNT(*) FROM mysql.user WHERE User = 'rentx_app' AND Host = 'localhost';
"@
	$stateOutput = Invoke-MySqlAsRoot -Sql $stateSql -OptionFile $defaultsFile
	$stateLines = Get-MySqlResultLines $stateOutput
	$databaseExists = $stateLines -contains "DATABASE_EXISTS`t1"
	$userExists = $stateLines -contains "USER_EXISTS`t1"
	Write-Host "Initial MySQL check: rentx database exists = $databaseExists; rentx_app@localhost exists = $userExists."
	if ($userExists) {
		Write-Host "rentx_app already exists; its password will not be changed."
		$appSecure = Read-Host "Enter the existing rentx_app password (input is hidden)" -AsSecureString
		$appPassword = Convert-SecureStringToPlainText $appSecure
		$appSecure.Dispose()
	}
	else {
		$appSecure = Read-Host "Choose a new strong password for the rentx_app MySQL user (input is hidden)" -AsSecureString
		$appPassword = Convert-SecureStringToPlainText $appSecure
		$appSecure.Dispose()
		if ($appPassword.Length -lt 16 -or $appPassword.Length -gt 128 -or $appPassword -match "[`r`n]") {
			throw "Choose a unique password between 16 and 128 characters without newlines."
		}
		$appConfirmSecure = Read-Host "Re-enter the rentx_app password to confirm (input is hidden)" -AsSecureString
		$appConfirm = Convert-SecureStringToPlainText $appConfirmSecure
		$appConfirmSecure.Dispose()
		if ($appPassword -cne $appConfirm) {
			throw "The two rentx_app password entries do not match."
		}
		$appConfirm = $null
	}

	$setupStatements = New-Object System.Collections.Generic.List[string]
	if (-not $databaseExists) {
		$setupStatements.Add("CREATE DATABASE IF NOT EXISTS rentx CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;") | Out-Null
	}
	if (-not $userExists) {
		$passwordLiteral = ConvertTo-MySqlLiteral $appPassword
		$setupStatements.Add("CREATE USER IF NOT EXISTS 'rentx_app'@'localhost' IDENTIFIED BY $passwordLiteral;") | Out-Null
		$setupStatements.Add("GRANT ALL PRIVILEGES ON rentx.* TO 'rentx_app'@'localhost';") | Out-Null
	}
	if ($setupStatements.Count -gt 0) {
		Invoke-MySqlAsRoot -Sql ($setupStatements -join "`n") -OptionFile $defaultsFile | Out-Null
	}

	$adminCheckSql = "SELECT 'DATABASE_OK', COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'rentx'; SELECT 'USER_OK', COUNT(*) FROM mysql.user WHERE User = 'rentx_app' AND Host = 'localhost';"
	$adminCheck = Invoke-MySqlAsRoot -Sql $adminCheckSql -OptionFile $defaultsFile
	$adminLines = Get-MySqlResultLines $adminCheck
	if ($adminLines -notcontains "DATABASE_OK`t1") {
		throw "MySQL did not confirm the RentX database exists."
	}
	if ($adminLines -notcontains "USER_OK`t1") {
		throw "MySQL did not confirm rentx_app@localhost exists."
	}

	if ($userExists) {
		$grantSql = "SHOW GRANTS FOR 'rentx_app'@'localhost';"
		$grantLines = Get-MySqlResultLines (Invoke-MySqlAsRoot -Sql $grantSql -OptionFile $defaultsFile)
		$requiredPrivileges = @("SELECT", "INSERT", "UPDATE", "DELETE", "CREATE", "ALTER", "INDEX", "REFERENCES")
		$grantedPrivileges = @()
		foreach ($grantLine in $grantLines) {
			$grantMatch = [regex]::Match($grantLine, '(?i)^GRANT\s+(.+?)\s+ON\s+(.+?)\s+TO\s+')
			if (-not $grantMatch.Success) {
				continue
			}
			$scope = $grantMatch.Groups[2].Value
			$privilegeText = $grantMatch.Groups[1].Value
			if ($scope -eq 'rentx.*' -or $scope -eq '`rentx`.*' -or $scope -eq '*.*') {
				if ($privilegeText -match '(?i)\bALL PRIVILEGES\b') {
					$grantedPrivileges += $requiredPrivileges
				}
				else {
					$grantedPrivileges += $privilegeText.Split(',') | ForEach-Object { $_.Trim().ToUpperInvariant() }
				}
			}
		}
		$missingPrivileges = @($requiredPrivileges | Where-Object { $grantedPrivileges -notcontains $_ })
		if ($missingPrivileges.Count -gt 0) {
			throw "Existing rentx_app@localhost is missing required RentX database privileges: $($missingPrivileges -join ', '). No account permissions were changed. Ask the database administrator before granting these privileges."
		}
		Write-Host "Existing rentx_app@localhost grants include the required RentX database privileges; no grants were changed."
	}
	Remove-Item -LiteralPath $defaultsFile -Force
	$defaultsFile = $null
	Write-Host "MySQL database, exact application account host, and required grants were verified."

	$appDefaultsFile = Join-Path $env:TEMP ("rentx-app-mysql-" + [Guid]::NewGuid().ToString("N") + ".cnf")
	$escapedAppPassword = $appPassword.Replace("\", "\\").Replace('"', '\"')
	$appOptionContents = "[client]`r`nuser=rentx_app`r`npassword=`"$escapedAppPassword`"`r`nprotocol=TCP`r`nhost=127.0.0.1`r`nport=3306`r`ndatabase=rentx`r`n"
	[System.IO.File]::WriteAllText($appDefaultsFile, $appOptionContents, (New-Object System.Text.UTF8Encoding($false)))
	if (-not (Test-Path -LiteralPath $appDefaultsFile -PathType Leaf)) {
		throw "Could not create the temporary MySQL application defaults file."
	}
	Set-CurrentUserOnlyAcl $appDefaultsFile
	try {
		$appConnectionSql = "SELECT 'APP_CONNECTION_OK', DATABASE(), CURRENT_USER();"
		$appConnectionOutput = Invoke-MySqlAsRoot -Sql $appConnectionSql -OptionFile $appDefaultsFile
	}
	catch {
		$mysqlError = $_.Exception.Message
		if ($mysqlError -match '(?i)ERROR 1045|Access denied for user') {
			throw "MySQL rejected the rentx_app password for localhost. The password and account were not changed."
		}
		if ($mysqlError -match '(?i)ERROR 1044|access denied for database') {
			throw "rentx_app authenticated but lacks permission to access database rentx. No existing grants were changed; approval is required before changing them."
		}
		throw "Could not verify the rentx_app database connection. MySQL reported: $mysqlError"
	}
	$appConnectionLines = Get-MySqlResultLines $appConnectionOutput
	if (-not ($appConnectionLines | Where-Object { $_ -match "^APP_CONNECTION_OK`trentx`trentx_app@localhost$" })) {
		throw "The rentx_app account connected, but MySQL did not confirm the expected database and authenticated host."
	}
	Write-Host "rentx_app credentials verified against database rentx and host localhost."
	Remove-Item -LiteralPath $appDefaultsFile -Force
	$appDefaultsFile = $null

	$env:RENTX_DB_URL = "jdbc:mysql://localhost:3306/rentx?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
	$env:RENTX_DB_USERNAME = "rentx_app"
	$env:RENTX_DB_PASSWORD = $appPassword
	$appPassword = $null

	Push-Location $projectRoot
	try {
		Write-Host "Running automated tests..."
		& .\mvnw.cmd test
		if ($LASTEXITCODE -ne 0) {
			throw "Automated tests failed with exit code $LASTEXITCODE."
		}

		$stdoutLog = Join-Path $projectRoot "target\rentx-mysql-startup.log"
		$stderrLog = Join-Path $projectRoot "target\rentx-mysql-startup-error.log"
		$applicationProcess = Start-Process -FilePath (Join-Path $projectRoot "mvnw.cmd") `
				-ArgumentList @("spring-boot:run") -WorkingDirectory $projectRoot `
				-RedirectStandardOutput $stdoutLog -RedirectStandardError $stderrLog -PassThru
		Remove-Item Env:RENTX_DB_PASSWORD

		$healthy = $false
		for ($attempt = 0; $attempt -lt 90; $attempt++) {
			if ($applicationProcess.HasExited) {
				$errorText = if (Test-Path $stderrLog) { Get-Content $stderrLog -Raw } else { "" }
				$outputText = if (Test-Path $stdoutLog) { Get-Content $stdoutLog -Raw } else { "" }
				throw "RentX exited during startup. Review target\rentx-mysql-startup.log. $errorText $outputText"
			}
			try {
				$healthResponse = Invoke-RestMethod -Uri "http://localhost:$port/api/health" -TimeoutSec 2
				$carsResponse = Invoke-RestMethod -Uri "http://localhost:$port/api/cars" -TimeoutSec 2
				if ($healthResponse.status -eq "UP" -and $healthResponse.application -eq "RentX") {
					Write-Host "Health check passed: $($healthResponse.status)"
					Write-Host "Car inventory passed: $(@($carsResponse).Count) cars returned"
					$healthy = $true
					$applicationVerified = $true
					break
				}
			}
			catch {
				Start-Sleep -Seconds 2
			}
		}
		if (-not $healthy) {
			$errorText = if (Test-Path $stderrLog) { Get-Content $stderrLog -Raw } else { "" }
			$outputText = if (Test-Path $stdoutLog) { Get-Content $stdoutLog -Raw } else { "" }
			throw "RentX did not pass health and inventory checks. Review target\rentx-mysql-startup.log. $errorText $outputText"
		}
		Write-Host "RentX is running at http://localhost:$port/ (PID $($applicationProcess.Id))."
		Write-Host "Stop it with: Stop-Process -Id $($applicationProcess.Id)"
	}
	finally {
		if ($applicationProcess -and -not $applicationVerified -and -not $applicationProcess.HasExited) {
			Stop-Process -Id $applicationProcess.Id -ErrorAction SilentlyContinue
		}
		Pop-Location
	}
}
finally {
	if ($defaultsFile -and (Test-Path -LiteralPath $defaultsFile)) {
		Remove-Item -LiteralPath $defaultsFile -Force
	}
	if ($appDefaultsFile -and (Test-Path -LiteralPath $appDefaultsFile)) {
		Remove-Item -LiteralPath $appDefaultsFile -Force
	}
	$adminPassword = $null
	$appPassword = $null
	Remove-Item Env:RENTX_DB_PASSWORD -ErrorAction SilentlyContinue
}
