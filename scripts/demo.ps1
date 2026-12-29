#Requires -Version 7.0
[CmdletBinding()]
param(
    [string]$PostgresBin,
    [string]$Estado = (Join-Path $env:LOCALAPPDATA 'LualmaraSolutions/demo-roles')
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $raiz 'backend'
$frontend = Join-Path $raiz 'frontend'
$base = 'lualmara_solutions_demo'
$usuarioDb = 'lualmara_demo'
$puertoDb = 55429
$puertoApi = 8089
$puertoWeb = 4210
$web = "http://127.0.0.1:$puertoWeb"
$api = "http://127.0.0.1:$puertoApi"

function Ejecutar([string]$comando, [string[]]$argumentos) {
    & $comando @argumentos
    if ($LASTEXITCODE -ne 0) { throw "$comando terminó con código $LASTEXITCODE." }
}

function Comprobar-Puerto([int]$puerto) {
    $cliente = [Net.Sockets.TcpClient]::new()
    try {
        $cliente.Connect('127.0.0.1', $puerto)
        throw "El puerto $puerto está ocupado. Cierra el servicio que lo usa antes de iniciar la demo."
    }
    catch [Net.Sockets.SocketException] {
        if ($_.Exception.SocketErrorCode -ne [Net.Sockets.SocketError]::ConnectionRefused) { throw }
    }
    finally { $cliente.Dispose() }
}

function Esperar-Http([string]$url, [Diagnostics.Process]$proceso, [string]$servicio) {
    $limite = (Get-Date).AddMinutes(3)
    while ((Get-Date) -lt $limite -and !$proceso.HasExited) {
        try {
            if ((Invoke-WebRequest -Uri $url -TimeoutSec 2 -ProgressAction SilentlyContinue).StatusCode -eq 200) { return }
        }
        catch { Start-Sleep -Seconds 1 }
    }
    throw "$url no respondió. Revisa los registros de $servicio en $Estado."
}

if (!$PostgresBin) {
    $initdb = Get-Command initdb.exe -ErrorAction SilentlyContinue
    if ($initdb) {
        $PostgresBin = Split-Path -Parent $initdb.Source
    }
    else {
        $instalacion = Get-ChildItem (Join-Path $env:ProgramFiles 'PostgreSQL') -Directory -ErrorAction SilentlyContinue |
            Where-Object Name -Match '^\d+(\.\d+)*$' |
            Sort-Object { [int]($_.Name -split '\.')[0] } -Descending | Select-Object -First 1
        if ($instalacion) { $PostgresBin = Join-Path $instalacion.FullName 'bin' }
    }
}
if (!$PostgresBin -or !(Test-Path -LiteralPath (Join-Path $PostgresBin 'initdb.exe'))) {
    throw 'Instala PostgreSQL o indica la carpeta bin con -PostgresBin.'
}
$PostgresBin = (Resolve-Path -LiteralPath $PostgresBin).Path
$java = (Get-Command java.exe).Source
$node = (Get-Command node.exe).Source

foreach ($puerto in @($puertoDb, $puertoApi, $puertoWeb)) { Comprobar-Puerto $puerto }
New-Item -ItemType Directory -Path $Estado -Force | Out-Null
$Estado = (Resolve-Path -LiteralPath $Estado).Path
$datos = Join-Path $Estado 'postgres'
$claveDb = Join-Path $Estado 'postgres.password'
if (!(Test-Path -LiteralPath $claveDb)) {
    if (Test-Path -LiteralPath (Join-Path $datos 'PG_VERSION')) {
        throw "Falta $claveDb. Usa otro directorio con -Estado para preparar una demo nueva."
    }
    [IO.File]::WriteAllText($claveDb, [Guid]::NewGuid().ToString('N'))
}

$entorno = @{
    PGPASSWORD = [IO.File]::ReadAllText($claveDb).Trim()
    SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:$puertoDb/$base"
    SPRING_DATASOURCE_USERNAME = $usuarioDb
    SPRING_FLYWAY_BASELINE_ON_MIGRATE = 'false'
    SPRING_PROFILES_ACTIVE = 'demo'
    NG_CLI_ANALYTICS = 'false'
    APP_IDENTIDAD_DOMINIO = 'empresaficticia.com'
    APP_RECORDATORIOS_ZONA = 'America/Bogota'
    APP_RECORDATORIOS_FESTIVOS = ' '
    SERVER_SERVLET_SESSION_COOKIE_SECURE = 'false'
}
$entorno.SPRING_DATASOURCE_PASSWORD = $entorno.PGPASSWORD
$entornoAnterior = @{}
$procesoDb = $null
$procesoApi = $null
$procesoWeb = $null

try {
    foreach ($nombre in $entorno.Keys) {
        $entornoAnterior[$nombre] = [Environment]::GetEnvironmentVariable($nombre, 'Process')
        [Environment]::SetEnvironmentVariable($nombre, $entorno[$nombre], 'Process')
    }

    Push-Location $backend
    try { Ejecutar '.\gradlew.bat' @('bootJar') }
    finally { Pop-Location }

    $ng = Join-Path $frontend 'node_modules/@angular/cli/bin/ng.js'
    if (!(Test-Path -LiteralPath $ng)) {
        Push-Location $frontend
        try { Ejecutar 'npm.cmd' @('ci') }
        finally { Pop-Location }
    }

    if (!(Test-Path -LiteralPath (Join-Path $datos 'PG_VERSION'))) {
        Ejecutar (Join-Path $PostgresBin 'initdb.exe') @(
            '-D', $datos, '-U', $usuarioDb, '--auth=scram-sha-256', '--pwfile', $claveDb, '--no-locale', '-E', 'UTF8'
        )
    }
    $inicioDb = @{
        FilePath = Join-Path $PostgresBin 'postgres.exe'
        ArgumentList = @('-D', ('"' + $datos + '"'), '-h', '127.0.0.1', '-p', $puertoDb)
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardError = Join-Path $Estado 'postgres.err.log'
    }
    $procesoDb = Start-Process @inicioDb
    $conexion = @('-h', '127.0.0.1', '-p', "$puertoDb", '-U', $usuarioDb)
    $limiteDb = (Get-Date).AddSeconds(45)
    do {
        & (Join-Path $PostgresBin 'pg_isready.exe') @conexion -d postgres -q
        if ($LASTEXITCODE -eq 0) { break }
        if ($procesoDb.HasExited -or (Get-Date) -gt $limiteDb) {
            throw "PostgreSQL no arrancó. Revisa $Estado/postgres.err.log."
        }
        Start-Sleep -Seconds 1
    } while ($true)

    $existe = Ejecutar (Join-Path $PostgresBin 'psql.exe') ($conexion + @(
        '-X', '-d', 'postgres', '-At', '-v', 'ON_ERROR_STOP=1', '-c', "SELECT 1 FROM pg_database WHERE datname = '$base'"
    ))
    if ($existe -ne '1') {
        Ejecutar (Join-Path $PostgresBin 'createdb.exe') ($conexion + @($base))
    }

    $jar = (Get-ChildItem (Join-Path $backend 'build/libs') -Filter '*.jar' |
        Where-Object Name -NotLike '*-plain.jar' | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
    Ejecutar $java @('-jar', $jar, 'demo', 'preparar')
    $inicioApi = @{
        FilePath = $java
        ArgumentList = @('-jar', ('"' + $jar + '"'), '--server.address=127.0.0.1', "--server.port=$puertoApi")
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = Join-Path $Estado 'backend.log'
        RedirectStandardError = Join-Path $Estado 'backend.err.log'
    }
    $procesoApi = Start-Process @inicioApi
    Esperar-Http "$api/api/health" $procesoApi 'backend'

    $proxy = Join-Path $Estado 'proxy.json'
    @{ '/api/**' = @{ target = $api } } | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath $proxy -Encoding utf8
    $inicioWeb = @{
        FilePath = $node
        WorkingDirectory = $frontend
        ArgumentList = @(
            ('"' + $ng + '"'), 'serve', '--host', '127.0.0.1', '--port', $puertoWeb, '--proxy-config', ('"' + $proxy + '"')
        )
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = Join-Path $Estado 'frontend.log'
        RedirectStandardError = Join-Path $Estado 'frontend.err.log'
    }
    $procesoWeb = Start-Process @inicioWeb
    Esperar-Http "$web/api/health" $procesoWeb 'frontend'

    Write-Host "Demo lista en $web/entrar"
    Write-Host 'Consulta las cuentas ficticias y sus contraseñas en docs/desarrollo-local.md.'
    Write-Host 'Pulsa Ctrl+C para detener los servicios de la demo.'
    while (!$procesoWeb.HasExited -and !$procesoApi.HasExited -and !$procesoDb.HasExited) {
        Start-Sleep -Seconds 1
    }
    throw "Un servicio de la demo se detuvo. Revisa los registros en $Estado."
}
finally {
    foreach ($proceso in @($procesoWeb, $procesoApi)) {
        if ($proceso -and !$proceso.HasExited) {
            Stop-Process -InputObject $proceso -ErrorAction SilentlyContinue
        }
    }
    if ($procesoDb -and !$procesoDb.HasExited) {
        & (Join-Path $PostgresBin 'pg_ctl.exe') -D $datos -m fast -w stop
    }
    foreach ($nombre in $entornoAnterior.Keys) {
        [Environment]::SetEnvironmentVariable($nombre, $entornoAnterior[$nombre], 'Process')
    }
}
