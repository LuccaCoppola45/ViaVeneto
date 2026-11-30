@echo off
rem Doble clic: abre instalar.ps1 como administrador (Windows pide permiso).
powershell -NoProfile -ExecutionPolicy Bypass -Command "Start-Process powershell -Verb RunAs -ArgumentList '-NoProfile -ExecutionPolicy Bypass -File \"%~dp0instalar.ps1\"'"
