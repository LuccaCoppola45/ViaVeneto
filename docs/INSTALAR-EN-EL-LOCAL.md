# Instalar Via Veneto en la PC del local

El sistema corre en la PC de la caja (Windows), que queda siempre prendida. Las tablets y celulares
entran por el wifi del local. No hace falta internet para usarlo.

## Instalar (una sola vez)

1. Copiar `ViaVeneto-local.zip` a la PC (pendrive, mail, Drive).
2. Clic derecho en el zip → **Extraer todo**.
3. Entrar a la carpeta y hacer doble clic en **INSTALAR.cmd**. Windows pregunta si permitís cambios: **Sí**.
4. Esperar. Si no tiene Java, lo instala solo (unos minutos). Al final aparece en verde:
   - `En esta PC: http://localhost:8081` (y queda un acceso directo "Via Veneto" en el escritorio).
   - `En tablets: http://192.168.X.X:8081` → anotar esa dirección.
5. Abrir el acceso directo y crear la primera persona con su PIN.
6. En cada tablet/celular: abrir Chrome, entrar a la dirección de las tablets y agregarla a la pantalla
   de inicio (menú ⋮ → "Agregar a pantalla principal").

El instalador además:
- deja el sistema arrancando solo cada vez que se prende la PC (aunque nadie inicie sesión);
- abre el puerto 8081 en el firewall para las tablets;
- evita que la PC se suspenda (si se suspende, las tablets dejan de andar).

## Que la dirección de las tablets no cambie

El router le puede cambiar la dirección a la PC (por ejemplo de `192.168.0.10` a `192.168.0.14`) y las
tablets dejan de encontrarla. Para evitarlo hay que entrar al router y "reservar" la IP de la PC
(se llama *reserva DHCP* o *IP fija*). Cada router es distinto: si no sabés cómo, se hace una vez y listo.

## Verlo desde casa (Tailscale)

Tailscale conecta la PC del local con tu celular o compu por internet, como si estuvieran en el mismo
wifi. Solo entran los dispositivos que agregues a tu cuenta: el sistema no queda publicado en internet.
Es gratis para uso personal.

1. **En la PC del local:** bajar Tailscale de https://tailscale.com/download (Windows), instalarlo y
   entrar con tu cuenta (por ejemplo, la de Google). Aparece un ícono al lado del reloj.
2. **Que no se desconecte:** clic en el ícono de Tailscale → *Preferences* → activar
   **Run unattended** (así sigue conectado aunque nadie inicie sesión en Windows después de un reinicio).
3. **En tu celular o compu:** instalar Tailscale (App Store / Play Store / tailscale.com) y entrar con
   **la misma cuenta**.
4. **La dirección:** en la app de Tailscale, buscar la PC del local en la lista y copiar su dirección
   (empieza con `100.`). Desde cualquier lado entrás a `http://100.x.x.x:8081` y te pide tu PIN como
   siempre. Si Tailscale ya estaba instalado al correr INSTALAR.cmd, el instalador también la muestra
   como "Desde afuera".

Para ver el sistema tenés que tener Tailscale prendido en tu celular/compu, y la PC del local tiene que
estar prendida y con internet. Si se corta internet en el local, ellos siguen trabajando normal; solo se
corta tu acceso desde afuera hasta que vuelva.

## Cobrar con el Point de Mercado Pago

Con el Point conectado, en "Cobrar" aparece el botón **📲 Point**: el monto (con la propina, si hay) se
manda solo al Point, el cliente paga con débito, crédito o QR, y Via Veneto anota el pago y cierra la mesa.
Si se corta internet, se cobra como siempre: monto a mano en el Point y "Débito"/"Crédito" en el sistema.

**Conectarlo (una sola vez, con la cuenta de Mercado Pago del negocio, la misma del Point):**

1. Entrar a https://www.mercadopago.com.ar/developers → **Tus integraciones** → **Crear aplicación**.
   Ponerle de nombre "Via Veneto" y, cuando pregunte qué vas a integrar, elegir pagos presenciales / **Point**
   (los nombres de las opciones pueden cambiar un poco).
2. Dentro de la aplicación, ir a **Credenciales de producción** (si pide activarlas, completar los datos que
   pide) y copiar el **Access Token** (empieza con `APP_USR-`). Esa clave es como una contraseña: no
   mandarla por chat ni mail.
3. En Via Veneto: **Carta y mesas → Point de Mercado Pago** → pegar el Access Token → **Conectar**.
4. Elegir el Point: los últimos números son los que figuran atrás del aparato. Al elegirlo pasa a
   "modo integrado" (recibe los cobros desde el sistema). Si el Point lo pide, reiniciarlo.
   Si no aparece ningún Point, revisar en la app de Mercado Pago que el Point esté asignado a una sucursal
   y una caja.
5. **Prueba:** abrir una mesa con algo barato, cobrar con 📲 Point usando una tarjeta propia, ver que la
   mesa se cierre sola y que en la Caja figure el pago. Después devolver ese pago desde la app de Mercado Pago.

**Para tener en cuenta:**
- Mientras el Point espera un cobro, no se puede mandar otro. Se puede cancelar desde el sistema
  ("Cancelar cobro") o desde el mismo Point. Si nadie paga, a los 10 minutos se cancela solo.
- Si en el Point aparece algo para confirmar o el sistema dice **"Revisá el cobro del Point"**, fijarse en
  la app de Mercado Pago si el pago entró y, si entró, cargarlo a mano en el sistema.
- Con el Point en modo integrado hay que probar si deja cobrar a mano desde el Point (para cuando no hay
  internet). Si no deja, avisarle a Lucca.

## Copias de seguridad

Todos los días a las 4 de la mañana (o al prender la PC, si estaba apagada) se guarda una copia en
`C:\ViaVeneto\copias\viaveneto-AAAA-MM-DD.zip`. Se guardan las últimas 30.

Para que las copias sobrevivan si se rompe la PC, conviene que vayan a la nube: instalar Google Drive
para escritorio y cambiar la carpeta de copias a una carpeta de Drive (pedírselo a Lucca).

## Actualizaciones (solas)

Cada cambio que Lucca sube a GitHub se publica como una versión nueva (v1, v2, v3...) en la sección
*Releases* del repo. La PC del local:

- **Se actualiza sola todos los días a las 5 de la mañana.** Si la PC estaba apagada a esa hora, no lo
  hace después (para no reiniciar el sistema en pleno servicio): espera al otro día.
- **Para actualizar en el momento:** doble clic en **"Actualizar Via Veneto"** en el escritorio
  (Windows pide permiso: **Sí**). Muestra qué hace y dice si quedó actualizado. Tarda menos de un minuto,
  y durante ese rato las tablets no andan: mejor hacerlo con el local tranquilo.

Antes de cambiar el programa guarda una copia de la base en `C:\ViaVeneto\copias\antes-de-vX.mv.db`.
Si la versión nueva no arranca, vuelve sola a la anterior. Todo queda anotado en
`C:\ViaVeneto\logs\actualizaciones.log`.

Si algún día el repo de GitHub pasa a ser privado, hay que volver a correr **INSTALAR.cmd**: pide una
clave de GitHub de solo lectura (*Settings → Developer settings → Fine-grained tokens*, con permiso
*Contents: Read-only* sobre el repo ViaVeneto) y la guarda en la PC.

Para reinstalar desde cero también sirve el zip: está en cada versión de *Releases*
(`ViaVeneto-local.zip`). Extraerlo y correr **INSTALAR.cmd**; los datos no se tocan.

## Si algo no anda

- **Las tablets no entran pero en la PC sí:** revisar que estén en el mismo wifi y que la dirección no
  haya cambiado (ver arriba).
- **No anda ni en la PC:** reiniciar la PC. Si sigue, mandarle a Lucca el archivo
  `C:\ViaVeneto\logs\viaveneto.log`.

## Desinstalar

Abrir PowerShell como administrador y correr `desinstalar.ps1`. Los datos quedan en `C:\ViaVeneto`.

## Para Lucca: cómo se arma cada versión

No hace falta hacer nada: al pushear a `main`, GitHub Actions (`.github/workflows/version.yml`) corre
los tests, arma el sistema y publica la versión en *Releases*. Si los tests fallan, no publica nada.

Para armar el zip a mano en la Mac (por ejemplo, sin internet): `./windows/armar-paquete.sh`. Deja
`paquete/ViaVeneto-local.zip` con versión "local"; la PC se pasa a la última de GitHub en la próxima
actualización.
