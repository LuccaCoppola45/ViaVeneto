@echo off
rem Acceso directo "Actualizar Via Veneto": busca una version nueva y la instala ahora.
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process powershell -Verb RunAs -ArgumentList '-NoProfile -ExecutionPolicy Bypass -File \"C:\ViaVeneto\actualizar.ps1\" -Interactivo'"
