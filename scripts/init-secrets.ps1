# Crea i file in .\secrets (ignorati da git). Non sovrascrive mai un valore gia' presente.
# Le chiavi API non passano da qui: docker compose le legge dalle variabili d'ambiente OPENAI_API_KEY e APP_ANTHROPIC_API_KEY.
# Si impostano con C:\dev\chiavi-api\gestisci-chiavi.ps1.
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
    foreach ($scope in "User", "Process", "Machine") {   # prima il valore salvato: quello del terminale puo' essere vecchio
        $v = [Environment]::GetEnvironmentVariable($name, $scope)
        if ($v) { return $v.Trim() }
    }
    return ""
}
Set-SecretFile "db_password" (New-Secret)
Set-SecretFile "admin_password" (New-Secret)
Set-SecretFile "pgadmin_password" (New-Secret)

foreach ($k in "OPENAI_API_KEY", "APP_ANTHROPIC_API_KEY") {
    $v = Get-Key $k
    if ($v) {
        [Environment]::SetEnvironmentVariable($k, $v, "Process")   # cosi' docker compose, lanciato subito dopo, la trova
        Write-Host "Chiave presente: $k"
    } else {
        Write-Host "Chiave mancante: $k. L'app si avvia lo stesso."
    }
}
$v = $null
Write-Host "La password di 'admin' e' nel file secrets\admin_password"
