# Crea i file in .\secrets (ignorati da git). Non sovrascrive mai un valore gia' presente.
# Le chiavi vengono copiate dalle variabili d'ambiente ANTHROPIC_API_KEY e OPENAI_API_KEY; non vengono mostrate.
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$dir = Join-Path $root "secrets"
New-Item -ItemType Directory -Force -Path $dir | Out-Null

function New-Secret {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    ([Convert]::ToBase64String($bytes) -replace '[/+=]', '').Substring(0, 24)
}
function Set-SecretFile($name, $value) {
    $path = Join-Path $dir $name
    if ((Test-Path $path) -and (Get-Item $path).Length -gt 0) { return }
    [System.IO.File]::WriteAllText($path, [string]$value)   # senza BOM e senza a capo finale
}
function Get-Key($name) {
    foreach ($scope in "Process", "User", "Machine") {
        $v = [Environment]::GetEnvironmentVariable($name, $scope)
        if ($v) { return $v.Trim() }
    }
    return ""
}
Set-SecretFile "db_password" (New-Secret)
Set-SecretFile "admin_password" (New-Secret)
Set-SecretFile "pgadmin_password" (New-Secret)
Set-SecretFile "anthropic_api_key" (Get-Key "ANTHROPIC_API_KEY")
Set-SecretFile "openai_api_key" (Get-Key "OPENAI_API_KEY")

foreach ($k in "anthropic_api_key", "openai_api_key") {
    if ((Get-Item (Join-Path $dir $k)).Length -eq 0) {
        Write-Host "Chiave mancante: secrets\$k e' vuoto. L'app si avvia lo stesso."
    } else {
        Write-Host "Chiave presente: secrets\$k"
    }
}
Write-Host "La password di 'admin' e' nel file secrets\admin_password"
