# Instala (o actualiza) Via Veneto en la PC del local.
# Se corre con INSTALAR.cmd, que lo abre como administrador.
# Volver a correrlo con un ViaVeneto.jar nuevo actualiza el sistema sin tocar los datos.

$ErrorActionPreference = 'Stop'
$Destino = 'C:\ViaVeneto'
$Puerto = 8081
$Tarea = 'ViaVeneto'
$Origen = $PSScriptRoot

function Paso($texto) { Write-Host ''; Write-Host "==> $texto" -ForegroundColor Cyan }

function Buscar-Java {
    $candidatos = @()
    $enPath = Get-Command java -ErrorAction SilentlyContinue
    if ($enPath) { $candidatos += $enPath.Source }
    $candidatos += Get-ChildItem 'C:\Program Files\Eclipse Adoptium\*\bin\java.exe' -ErrorAction SilentlyContinue |
        ForEach-Object { $_.FullName }
    foreach ($java in $candidatos) {
        $version = cmd /c "`"$java`" -version 2>&1" | Out-String
        if ($version -match 'version "(\d+)' -and [int]$Matches[1] -ge 21) { return $java }
    }
    return $null
}

try {
    if (-not (Test-Path "$Origen\ViaVeneto.jar")) {
        throw "No encuentro ViaVeneto.jar al lado de este archivo. Descomprimí el .zip completo y volvé a probar."
    }

    Paso 'Buscando Java 21'
    $java = Buscar-Java
    if (-not $java) {
        Write-Host 'No está instalado. Lo instalo (puede tardar unos minutos)...'
        winget install --id EclipseAdoptium.Temurin.21.JRE -e --silent --accept-package-agreements --accept-source-agreements
        $java = Buscar-Java
        if (-not $java) {
            throw 'No se pudo instalar Java 21. Bajalo de https://adoptium.net (Temurin 21, Windows x64, .msi), instalalo y volvé a correr INSTALAR.cmd.'
        }
    }
    Write-Host "Java: $java"

    Paso "Copiando el sistema a $Destino"
    if (Get-ScheduledTask -TaskName $Tarea -ErrorAction SilentlyContinue) {
        Stop-ScheduledTask -TaskName $Tarea
        Start-Sleep -Seconds 5
    }
    New-Item -ItemType Directory -Force -Path $Destino, "$Destino\datos", "$Destino\copias", "$Destino\logs" | Out-Null
    Copy-Item "$Origen\ViaVeneto.jar" "$Destino\ViaVeneto.jar" -Force

    Paso 'Configurando que arranque solo al prender la PC'
    $argumentos = "-Xmx1g -Duser.timezone=America/Argentina/Buenos_Aires -jar `"$Destino\ViaVeneto.jar`" --spring.profiles.active=local --server.port=$Puerto"
    $accion = New-ScheduledTaskAction -Execute $java -Argument $argumentos -WorkingDirectory $Destino
    $disparador = New-ScheduledTaskTrigger -AtStartup
    $opciones = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable `
        -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1)
    $usuario = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
    Register-ScheduledTask -TaskName $Tarea -Action $accion -Trigger $disparador -Settings $opciones -Principal $usuario -Force | Out-Null

    Paso 'Abriendo el puerto para las tablets'
    if (-not (Get-NetFirewallRule -DisplayName 'Via Veneto' -ErrorAction SilentlyContinue)) {
        New-NetFirewallRule -DisplayName 'Via Veneto' -Direction Inbound -Protocol TCP -LocalPort $Puerto -Action Allow -Profile Any | Out-Null
    }

    Paso 'Evitando que la PC se suspenda'
    powercfg /change standby-timeout-ac 0
    powercfg /change hibernate-timeout-ac 0

    Paso 'Creando el acceso directo en el escritorio'
    Set-Content -Path "$env:PUBLIC\Desktop\Via Veneto.url" -Value "[InternetShortcut]`r`nURL=http://localhost:$Puerto/"

    Paso 'Arrancando el sistema'
    Start-ScheduledTask -TaskName $Tarea
    $anda = $false
    for ($i = 0; $i -lt 60 -and -not $anda; $i++) {
        try {
            Invoke-WebRequest "http://localhost:$Puerto/api/auth/estado" -UseBasicParsing -TimeoutSec 2 | Out-Null
            $anda = $true
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    if (-not $anda) {
        throw "El sistema no arrancó. Mirá el archivo $Destino\logs\viaveneto.log y pasáselo a Lucca."
    }

    $ips = Get-NetIPAddress -AddressFamily IPv4 |
        Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
        ForEach-Object { $_.IPAddress }

    Write-Host ''
    Write-Host 'Listo. Via Veneto está funcionando.' -ForegroundColor Green
    Write-Host "En esta PC:   http://localhost:$Puerto  (acceso directo en el escritorio)"
    foreach ($ip in $ips) {
        $partes = $ip.Split('.')
        if ($partes[0] -eq '100' -and [int]$partes[1] -ge 64 -and [int]$partes[1] -le 127) {
            Write-Host "Desde afuera: http://${ip}:$Puerto  (con Tailscale)" -ForegroundColor Yellow
        } else {
            Write-Host "En tablets:   http://${ip}:$Puerto" -ForegroundColor Yellow
        }
    }
    Write-Host "Copias diarias de la base: $Destino\copias"
} catch {
    Write-Host ''
    Write-Host "Hubo un problema: $($_.Exception.Message)" -ForegroundColor Red
}

Write-Host ''
Read-Host 'Apretá Enter para cerrar'
