# Instala (o actualiza) Via Veneto en la PC del local.
# Se corre con INSTALAR.cmd, que lo abre como administrador.
# Volver a correrlo con un ViaVeneto.jar nuevo actualiza el sistema sin tocar los datos.

$ErrorActionPreference = 'Stop'
$Destino = 'C:\ViaVeneto'
$Puerto = 8081
$Tarea = 'ViaVeneto'
$TareaActualizar = 'ViaVeneto-Actualizar'
$Repo = 'LuccaCoppola45/ViaVeneto'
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
    Copy-Item "$Origen\actualizar.ps1", "$Origen\ACTUALIZAR.cmd" $Destino -Force
    if (Test-Path "$Origen\version.txt") { Copy-Item "$Origen\version.txt" $Destino -Force }

    Paso 'Configurando que arranque solo al prender la PC'
    $argumentos = "-Xmx1g -Duser.timezone=America/Argentina/Buenos_Aires -jar `"$Destino\ViaVeneto.jar`" --spring.profiles.active=local --server.port=$Puerto"
    $accion = New-ScheduledTaskAction -Execute $java -Argument $argumentos -WorkingDirectory $Destino
    $disparador = New-ScheduledTaskTrigger -AtStartup
    $opciones = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable `
        -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1)
    $usuario = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
    Register-ScheduledTask -TaskName $Tarea -Action $accion -Trigger $disparador -Settings $opciones -Principal $usuario -Force | Out-Null

    Paso 'Configurando las actualizaciones automáticas (todos los días a las 5)'
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $repoPublico = $true
    try {
        Invoke-WebRequest "https://api.github.com/repos/$Repo" -UseBasicParsing -Headers @{ 'User-Agent' = 'ViaVeneto' } | Out-Null
    } catch {
        if ($_.Exception.Response.StatusCode.value__ -eq 404) { $repoPublico = $false }
        else { Write-Host 'No pude revisar GitHub (¿hay internet?). Las actualizaciones se van a intentar igual.' -ForegroundColor Yellow }
    }
    if (-not $repoPublico -and -not (Test-Path "$Destino\github-token.txt")) {
        Write-Host 'El código está en un repo privado: hace falta la clave de GitHub de solo lectura que te pasó Lucca.'
        $clave = (Read-Host 'Pegá la clave y apretá Enter (o dejalo vacío para saltear)').Trim()
        if ($clave) {
            try {
                Invoke-WebRequest "https://api.github.com/repos/$Repo" -UseBasicParsing -Headers @{ 'User-Agent' = 'ViaVeneto'; 'Authorization' = "Bearer $clave" } | Out-Null
                Set-Content -Path "$Destino\github-token.txt" -Value $clave -NoNewline
                # Solo la pueden leer el sistema y los administradores
                icacls "$Destino\github-token.txt" /inheritance:r /grant:r '*S-1-5-18:F' '*S-1-5-32-544:F' | Out-Null
                Write-Host 'Clave guardada.'
            } catch {
                Write-Host 'Esa clave no funciona. Las actualizaciones automáticas no van a andar hasta cargar una buena (volver a correr INSTALAR.cmd).' -ForegroundColor Yellow
            }
        } else {
            Write-Host 'Sin clave no se puede actualizar solo. Se puede cargar después volviendo a correr INSTALAR.cmd.' -ForegroundColor Yellow
        }
    }
    # Sin StartWhenAvailable: si la PC estaba apagada a las 5, NO se actualiza en pleno servicio.
    $accionAct = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$Destino\actualizar.ps1`"" -WorkingDirectory $Destino
    $disparadorAct = New-ScheduledTaskTrigger -Daily -At '05:00'
    $opcionesAct = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit (New-TimeSpan -Minutes 30)
    Register-ScheduledTask -TaskName $TareaActualizar -Action $accionAct -Trigger $disparadorAct -Settings $opcionesAct -Principal $usuario -Force | Out-Null

    Paso 'Abriendo el puerto para las tablets'
    if (-not (Get-NetFirewallRule -DisplayName 'Via Veneto' -ErrorAction SilentlyContinue)) {
        New-NetFirewallRule -DisplayName 'Via Veneto' -Direction Inbound -Protocol TCP -LocalPort $Puerto -Action Allow -Profile Any | Out-Null
    }

    Paso 'Evitando que la PC se suspenda'
    powercfg /change standby-timeout-ac 0
    powercfg /change hibernate-timeout-ac 0

    Paso 'Creando el acceso directo en el escritorio'
    Set-Content -Path "$env:PUBLIC\Desktop\Via Veneto.url" -Value "[InternetShortcut]`r`nURL=http://localhost:$Puerto/"
    $atajo = (New-Object -ComObject WScript.Shell).CreateShortcut("$env:PUBLIC\Desktop\Actualizar Via Veneto.lnk")
    $atajo.TargetPath = "$Destino\ACTUALIZAR.cmd"
    $atajo.WorkingDirectory = $Destino
    $atajo.Description = 'Busca una versión nueva de Via Veneto y la instala'
    $atajo.Save()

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
    $version = if (Test-Path "$Destino\version.txt") { (Get-Content "$Destino\version.txt" -Raw).Trim() } else { 'sin número' }
    Write-Host "Versión instalada: $version. Se actualiza sola todos los días a las 5 (o con 'Actualizar Via Veneto')."
} catch {
    Write-Host ''
    Write-Host "Hubo un problema: $($_.Exception.Message)" -ForegroundColor Red
}

Write-Host ''
Read-Host 'Apretá Enter para cerrar'
