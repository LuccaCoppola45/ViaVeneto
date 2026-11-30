#!/usr/bin/env bash
# Arma paquete/ViaVeneto-local.zip con el sistema listo para la PC del local:
# el front de Angular adentro del jar, más los scripts de instalación.
set -euo pipefail
cd "$(dirname "$0")/.."

echo "==> Compilando el frontend"
(cd viaveneto-frontend && npm ci --no-audit --no-fund && npm run build -- --configuration production)

echo "==> Compilando el backend con el frontend adentro"
rm -rf src/main/resources/static
mkdir -p src/main/resources/static
cp -R viaveneto-frontend/dist/viaveneto-frontend/browser/. src/main/resources/static/
trap 'rm -rf src/main/resources/static' EXIT
./mvnw -q clean package -DskipTests

echo "==> Armando el paquete"
rm -rf paquete
mkdir -p paquete/ViaVeneto
cp "$(ls target/*.jar | grep -v -e '\.original$' -e '-plain\.jar$' | head -1)" paquete/ViaVeneto/ViaVeneto.jar
cp windows/INSTALAR.cmd windows/instalar.ps1 windows/desinstalar.ps1 \
   windows/ACTUALIZAR.cmd windows/actualizar.ps1 paquete/ViaVeneto/
cp docs/INSTALAR-EN-EL-LOCAL.md paquete/ViaVeneto/LEEME.md
# GitHub pone el número de versión (v12, v13...). Armado a mano queda "local" y la PC
# se pasa sola a la última versión publicada en la próxima actualización.
printf '%s' "${VIAVENETO_VERSION:-local}" > paquete/ViaVeneto/version.txt
(cd paquete && rm -f ViaVeneto-local.zip && zip -qr ViaVeneto-local.zip ViaVeneto)

echo "Listo: paquete/ViaVeneto-local.zip"
