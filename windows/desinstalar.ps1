# Saca el arranque automático y la regla del firewall.
# NO borra C:\ViaVeneto: ahí quedan los datos y las copias.
# Correrlo como administrador (clic derecho > Ejecutar con PowerShell no alcanza: abrir PowerShell como administrador).

$Tarea = 'ViaVeneto'
if (Get-ScheduledTask -TaskName $Tarea -ErrorAction SilentlyContinue) {
    Stop-ScheduledTask -TaskName $Tarea
    Unregister-ScheduledTask -TaskName $Tarea -Confirm:$false
}
if (Get-ScheduledTask -TaskName 'ViaVeneto-Actualizar' -ErrorAction SilentlyContinue) {
    Unregister-ScheduledTask -TaskName 'ViaVeneto-Actualizar' -Confirm:$false
}
Get-NetFirewallRule -DisplayName 'Via Veneto' -ErrorAction SilentlyContinue | Remove-NetFirewallRule
Remove-Item "$env:PUBLIC\Desktop\Via Veneto.url", "$env:PUBLIC\Desktop\Actualizar Via Veneto.lnk" -ErrorAction SilentlyContinue
Write-Host 'Listo. Los datos siguen en C:\ViaVeneto.'
