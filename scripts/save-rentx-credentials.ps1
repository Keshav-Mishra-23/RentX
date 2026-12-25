$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$mysqlClient = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
$credentialDirectory = Join-Path $env:APPDATA "RentX"
$credentialFile = Join-Path $credentialDirectory "mysql-credentials.xml"
$temporaryDefaultsFile = $null
$password = $null

function Set-CurrentUserOnlyAcl([string]$Path, [bool]$IsDirectory) {
	$acl = if ($IsDirectory) {
		New-Object System.Security.AccessControl.DirectorySecurity
	}
	else {
		New-Object System.Security.AccessControl.FileSecurity
	}
	$acl.SetAccessRuleProtection($true, $false)
	$currentIdentity = [System.Security.Principal.WindowsIdentity]::GetCurrent()
	$acl.SetOwner($currentIdentity.User)
	$accessRule = New-Object System.Security.AccessControl.FileSystemAccessRule(
		$currentIdentity.User,
		[System.Security.AccessControl.FileSystemRights]::FullControl,
		[System.Security.AccessControl.AccessControlType]::Allow)
	$acl.AddAccessRule($accessRule)
	Set-Acl -LiteralPath $Path -AclObject $acl
}

function Invoke-MySqlCredentialCheck([string]$OptionFile) {
	$startInfo = New-Object System.Diagnostics.ProcessStartInfo
	$startInfo.FileName = $mysqlClient
	$quotedOptionFile = '"' + $OptionFile.Replace('"', '\"') + '"'
	$startInfo.Arguments = "--defaults-extra-file=$quotedOptionFile --batch --skip-column-names"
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
	$process.StandardInput.WriteLine("SELECT CONCAT('RENTX_CREDENTIAL_OK|', DATABASE(), '|', CURRENT_USER());")
	$process.StandardInput.Close()
	$process.WaitForExit()
	$output = $outputTask.Result.Trim()
	if ($process.ExitCode -ne 0) {
		throw "MySQL could not verify the rentx_app credentials. The account and grants were not changed."
	}
	if ($output -ne "RENTX_CREDENTIAL_OK|rentx|rentx_app@localhost") {
		throw "MySQL did not confirm the expected rentx database and rentx_app@localhost account."
	}
}

try {
	if (-not (Test-Path -LiteralPath $mysqlClient -PathType Leaf)) {
		throw "MySQL client not found at '$mysqlClient'. Install MySQL Server 8.0 or update the client path in this script."
	}

	$service = Get-Service -Name "MySQL80" -ErrorAction SilentlyContinue
	if (-not $service -or $service.Status -ne "Running") {
		throw "The MySQL80 service is not running. Start the service, then run this script again."
	}

	$passwordSecure = Read-Host "Enter the existing rentx_app password once (input is hidden)" -AsSecureString
	$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($passwordSecure)
	try {
		$password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
	}
	finally {
		[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
		$passwordSecure.Dispose()
	}
	if ([string]::IsNullOrEmpty($password) -or $password -match "[`r`n]") {
		throw "The rentx_app password cannot be empty or contain a newline."
	}

	$temporaryDefaultsFile = Join-Path $env:TEMP ("rentx-credential-check-" + [Guid]::NewGuid().ToString("N") + ".cnf")
	$escapedPassword = $password.Replace("\", "\\").Replace('"', '\"')
	$optionContents = "[client]`r`nuser=rentx_app`r`npassword=`"$escapedPassword`"`r`nprotocol=TCP`r`nhost=127.0.0.1`r`nport=3306`r`ndatabase=rentx`r`n"
	[System.IO.File]::WriteAllText($temporaryDefaultsFile, $optionContents, (New-Object System.Text.UTF8Encoding($false)))
	Set-CurrentUserOnlyAcl $temporaryDefaultsFile $false
	Invoke-MySqlCredentialCheck $temporaryDefaultsFile
	Remove-Item -LiteralPath $temporaryDefaultsFile -Force
	$temporaryDefaultsFile = $null

	if (-not (Test-Path -LiteralPath $credentialDirectory -PathType Container)) {
		New-Item -ItemType Directory -Path $credentialDirectory | Out-Null
	}
	Set-CurrentUserOnlyAcl $credentialDirectory $true

	$securePassword = ConvertTo-SecureString -String $password -AsPlainText -Force
	$encryptedPassword = ConvertFrom-SecureString -SecureString $securePassword
	$credentialXml = @"
<?xml version="1.0" encoding="utf-8"?>
<RentXCredentials>
  <DatabaseUrl>jdbc:mysql://localhost:3306/rentx?useSSL=false&amp;allowPublicKeyRetrieval=true&amp;serverTimezone=UTC</DatabaseUrl>
  <Username>rentx_app</Username>
  <EncryptedPassword>$encryptedPassword</EncryptedPassword>
</RentXCredentials>
"@
	[System.IO.File]::WriteAllText($credentialFile, $credentialXml, (New-Object System.Text.UTF8Encoding($false)))
	Set-CurrentUserOnlyAcl $credentialFile $false
	$securePassword.Dispose()
	Write-Host "Verified existing rentx_app access and saved its credential encrypted for this Windows user."
	Write-Host "Future starts do not require the MySQL root password or database provisioning."
}
finally {
	if ($temporaryDefaultsFile -and (Test-Path -LiteralPath $temporaryDefaultsFile)) {
		Remove-Item -LiteralPath $temporaryDefaultsFile -Force
	}
	$password = $null
	$escapedPassword = $null
	$optionContents = $null
	$encryptedPassword = $null
}
