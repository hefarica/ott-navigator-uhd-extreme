# Fixtures sintéticos para REA-0

El bundle `v2-20261211T203000Z` contiene cuatro canales locales, una biblioteca VOD, EPG, subtítulos y todos sus medios. Son clips finitos para pruebas dirigidas del original 1.7.6.1. No acreditan soak, LL-HLS, conexión única ni efectos de la app.

El recibo `v2-20261211T203000Z/receipt-v2.json` incluye los hashes, origen y 47 comprobaciones HTTP en loopback. El servidor usado para esa comprobación ya se cerró. El APK original no forma parte del bundle.

## Reanudación después de reservar el entorno

Comprobar previamente el registro operativo de recursos y el propietario del puerto 18761. No iniciar otro listener sobre un puerto ocupado ni detener procesos ajenos. Desde el clon de auditoría, la raíz a servir es `tools/fixtures`:

```powershell
python -m http.server 18761 --bind 127.0.0.1 --directory tools/fixtures
```

En el AVD Android, importar solo:

```text
http://10.0.2.2:18761/v2-20261211T203000Z/rea0-v2.m3u
```

No se necesita el proveedor Xtream para este recorrido. El código `10.0.2.2` es el alias del host para este AVD; no se propone como dirección para un dispositivo físico. Mantener un solo operador de UI y recoger capturas/XML mediante el capturador auditado. Cerrar al terminar el servidor que haya iniciado el dueño de esta sesión.

El evento se generó con fecha base `2026-12-11T20:30:00Z`, fin `2026-12-11T22:00:00Z` y expiración `2026-12-12T20:30:00Z`. Si se usa otra ventana temporal, conservar este bundle y generar otro directorio fechado. El generador `tools/make_fixtures_v2.py` necesita los assets/recibo de entrada identificados; no sobrescribe salidas existentes.

El DASH preparado tiene dos Periods de 16 s y los HLS duran 12 s. Verificar dentro de OTT la transición DASH, radio, eventos, subtítulos y EPG antes de aceptar esas filas. La existencia del manifiesto y HTTP 200 solo prueban la preparación de los archivos.
