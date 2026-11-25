param(
    [Parameter(Mandatory = $true)]
    [string]$SqlSource
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$seed = Join-Path $PSScriptRoot 'mysql-init'
$envPath = Join-Path $root '.env'
$secretDir = Join-Path $root '.secrets'
$keyPath = Join-Path $secretDir 'foro.jks'
$utf8 = New-Object System.Text.UTF8Encoding($false, $true)
$databases = @('user', 'item', 'cart', 'trade', 'pay')

foreach ($database in $databases) {
    $source = Join-Path $SqlSource "hm-$database.sql"
    if (-not (Test-Path -LiteralPath $source -PathType Leaf)) {
        throw "Missing SQL file: $source"
    }
}

New-Item -ItemType Directory -Path $seed -Force | Out-Null
foreach ($database in $databases) {
    $source = Join-Path $SqlSource "hm-$database.sql"
    $content = [IO.File]::ReadAllText($source, $utf8)
    $oldName = 'hm-' + $database
    $newName = 'foro-' + $database
    $identifier = '`' + $oldName + '`'
    $useDatabase = '(?im)^USE\s+' + [regex]::Escape($identifier) + '\s*;'
    $createDatabase = '(?im)^CREATE DATABASE\s+(?:IF NOT EXISTS\s+)?' + [regex]::Escape($identifier)
    if ($content -notmatch $useDatabase -or $content -notmatch $createDatabase) {
        throw "Expected CREATE DATABASE and USE for $oldName in $source"
    }
    $output = $content.Replace($identifier, ('`' + $newName + '`'))
    [IO.File]::WriteAllText((Join-Path $seed "$newName.sql"), $output, $utf8)
    Write-Output "Prepared $newName.sql"
}

if ((Test-Path -LiteralPath $envPath) -and (Test-Path -LiteralPath $keyPath)) {
    Write-Output 'Kept existing .env and JWT keystore.'
    return
}
if ((Test-Path -LiteralPath $envPath) -or (Test-Path -LiteralPath $keyPath)) {
    throw 'Only one of .env and .secrets/foro.jks exists. Restore the matching file before continuing.'
}

function New-LocalPassword {
    $bytes = New-Object byte[] 24
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
        [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
    } finally {
        $rng.Dispose()
    }
}

$keytool = (Get-Command keytool -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
$dbRootPassword = New-LocalPassword
$dbPassword = New-LocalPassword
$mqPassword = New-LocalPassword
$jwtPassword = New-LocalPassword
New-Item -ItemType Directory -Path $secretDir -Force | Out-Null

$previousPassword = [Environment]::GetEnvironmentVariable('FORO_PREPARE_JWT_PASSWORD', 'Process')
try {
    [Environment]::SetEnvironmentVariable('FORO_PREPARE_JWT_PASSWORD', $jwtPassword, 'Process')
    & $keytool -genkeypair -alias foro -keyalg RSA -keysize 2048 -validity 365 `
        -storetype JKS -keystore $keyPath -dname 'CN=Foro Local' `
        -storepass:env FORO_PREPARE_JWT_PASSWORD -keypass:env FORO_PREPARE_JWT_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'Could not generate the local JWT keystore.' }
} finally {
    [Environment]::SetEnvironmentVariable('FORO_PREPARE_JWT_PASSWORD', $previousPassword, 'Process')
}

[IO.File]::WriteAllLines($envPath, [string[]]@(
    'FORO_JWT_ALIAS=foro'
    "FORO_JWT_PASSWORD=$jwtPassword"
    "MYSQL_ROOT_PASSWORD=$dbRootPassword"
    "FORO_DB_PW=$dbPassword"
    'RABBITMQ_USER=foro'
    "RABBITMQ_PASSWORD=$mqPassword"
), $utf8)
Write-Output 'Created local .env and JWT keystore. Both are ignored by Git.'
