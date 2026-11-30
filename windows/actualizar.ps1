# Baja la última versión de Via Veneto publicada en GitHub y la instala.
# Lo corre solo la tarea "ViaVeneto-Actualizar" todos los días a las 5, y a mano el acceso
# directo "Actualizar Via Veneto" (ACTUALIZAR.cmd). Anota todo en logs\actualizaciones.log.
# Antes de cambiar el programa guarda una copia de la base; si la versión nueva no arranca,
# vuelve sola a la anterior.

param([switch]$Interactivo)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Dir = 'C:\ViaVeneto'
$Repo = 'LuccaCoppola45/ViaVeneto'
$Puerto = 8081
$Tarea = 'ViaVeneto'
$Registro = "$Dir\logs\actualizaciones.log"

function Anotar($texto, $color = 'Gray') {
    New-Item -ItemType Directory -Force -Path (Split-Path $Registro) | Out-Null
    Add-Content -Path $Registro -Value "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')  $texto"
    if ($Interactivo) { Write-Host $texto -ForegroundColor $color }
}

function Encabezados {
    $h = @{ 'User-Agent' = 'ViaVeneto-actualizador'; 'Accept' = 'application/vnd.github+json' }
    if (Test-Path "$Dir\github-token.txt") {
        $h['Authorization'] = 'Bearer ' + (Get-Content "$Dir\github-token.txt" -Raw).Trim()
    }
    return $h
}

function Anda {
    try {
        Invoke-WebRequest "http://localhost:$Puerto/api/auth/estado" -UseBasicParsing -TimeoutSec 3 | Out-Null
        return $true
    } catch { return $false }
}

function Esperar-Arranque {
    for ($i = 0; $i -lt 60; $i++) {
        if (Anda) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

function Frenar {
    Stop-ScheduledTask -TaskName $Tarea -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 5
}

function Arrancar {
    Start-ScheduledTask -TaskName $Tarea
    return (Esperar-Arranque)
}

try {
    try {
        $release = Invoke-RestMethod "https://api.github.com/repos/$Repo/releases/latest" -Headers (Encabezados)
    } catch {
        $codigo = $_.Exception.Response.StatusCode.value__
        if ($codigo -eq 404 -and -not (Test-Path "$Dir\github-token.txt")) {
            throw 'GitHub no muestra versiones: o todavía no hay ninguna publicada o el repo es privado (en ese caso, volver a correr INSTALAR.cmd para cargar la clave).'
        }
        throw "No pude consultar GitHub (¿hay internet?): $($_.Exception.Message)"
    }

    $nueva = $release.tag_name
    $actual = if (Test-Path "$Dir\version.txt") { (Get-Content "$Dir\version.txt" -Raw).Trim() } else { '' }
    if ($nueva -eq $actual) {
        Anotar "Ya está en la última versión ($actual)." 'Green'
        return
    }

    $archivo = $release.assets | Where-Object { $_.name -eq 'ViaVeneto.jar' } | Select-Object -First 1
    if (-not $archivo) { throw "La versión $nueva no tiene ViaVeneto.jar." }

    Anotar "Bajando la versión $nueva (instalada: $(if ($actual) { $actual } else { 'sin número' }))..."
    $h = Encabezados
    $h['Accept'] = 'application/octet-stream'
    Invoke-WebRequest $archivo.url -Headers $h -OutFile "$Dir\ViaVeneto.jar.nuevo" -UseBasicParsing
    if ((Get-Item "$Dir\ViaVeneto.jar.nuevo").Length -ne $archivo.size) {
        Remove-Item "$Dir\ViaVeneto.jar.nuevo" -Force
        throw 'La descarga salió incompleta. Se intenta de nuevo en la próxima actualización.'
    }

    Anotar 'Frenando el sistema para cambiar el programa...'
    Frenar
    Copy-Item "$Dir\ViaVeneto.jar" "$Dir\ViaVeneto.jar.anterior" -Force
    if (Test-Path "$Dir\datos\viaveneto.mv.db") {
        Copy-Item "$Dir\datos\viaveneto.mv.db" "$Dir\copias\antes-de-$nueva.mv.db" -Force
        # De estas copias alcanza con las últimas 5
        Get-ChildItem "$Dir\copias\antes-de-*.mv.db" | Sort-Object LastWriteTime -Descending |
            Select-Object -Skip 5 | Remove-Item -Force
    }
    Move-Item "$Dir\ViaVeneto.jar.nuevo" "$Dir\ViaVeneto.jar" -Force

    Anotar 'Arrancando la versión nueva...'
    if (Arrancar) {
        Set-Content -Path "$Dir\version.txt" -Value $nueva -NoNewline
        Anotar "Listo: Via Veneto quedó actualizado a $nueva." 'Green'
    } else {
        Anotar "La versión $nueva no arrancó. Vuelvo a la anterior." 'Yellow'
        Frenar
        Copy-Item "$Dir\ViaVeneto.jar.anterior" "$Dir\ViaVeneto.jar" -Force
        if (Arrancar) {
            Anotar "Volvió a andar con la versión anterior ($actual). Avisar a Lucca que $nueva no arrancó." 'Yellow'
        } else {
            Anotar 'ATENCIÓN: tampoco arranca la versión anterior. Reiniciar la PC y avisar a Lucca.' 'Red'
        }
    }
} catch {
    Anotar "No se actualizó: $($_.Exception.Message)" 'Red'
    # Pase lo que pase, el sistema tiene que quedar andando
    if (-not (Anda)) { Start-ScheduledTask -TaskName $Tarea -ErrorAction SilentlyContinue }
} finally {
    if ($Interactivo) {
        Write-Host ''
        Read-Host 'Apretá Enter para cerrar'
    }
}
