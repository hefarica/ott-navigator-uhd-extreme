# Cristal 924AP · Guía de uso

La app aparece como **Cristal924-AP**. Está preparada para instalarse junto a las versiones anteriores. El archivo entregado se encuentra en `Descargas\Cristal-924`. Esta entrega se verificó en PC. Los tiempos en el Xiaomi quedan pendientes.

## Programación automática

1. Al abrir la 924, iniciá sesión con tu cuenta habitual si la app lo solicita. Cada paquete de Android tiene su almacenamiento privado. La 924 no extrae la cuenta de otra instalación.
2. Abrí la guía. Cristal consulta el catálogo en directo e inicia la carga XMLTV automáticamente. Si hay una copia local válida, podés consultar la programación mientras llega la nueva.
3. **Probar EPG** permite revisar la hora de la última carga, la próxima revisión, la cobertura y la causa de un error. **Reintentar** sirve para una prueba inmediata. No hace falta usarlo periódicamente.
4. Un clic lleva al directo. La pulsación larga permite consultar archivo cuando el canal y el programa admiten reproducción diferida. El proveedor decide qué programas conserva.

En condiciones normales la revisión se hace a las seis horas. Ante una descarga fallida o ausencia de programación, se vuelve a intentar tras 15 minutos. Con la app cerrada, el control se reactiva al iniciar sesión. Si el servidor exige HTTP, las solicitudes a ese panel viajan sin cifrar. La guía se limita al origen configurado. La pantalla de diagnóstico omite los datos de acceso.

## Navegación y reproducción

- En la interfaz de TV, el buscador trabaja dentro de la categoría. El listado presenta bloques de 200 y recupera el canal y la posición. CH+ y CH− cambian de canal.
- En **LAB → Estado de motores** se puede consultar la validación LAB 4, reserva, formato, imagen, deriva A/V, cadencia, estado térmico y huellas. Un dato pendiente significa que no hay una muestra reciente y aplicable.
- En **CC** elegí una pista de texto compatible, estilo y desplazamiento entre −5 y +5 s. En **A/V** el botón Menú cambia la referencia del ajuste manual. El efecto relativo se realiza sobre audio PCM.
- En los ajustes, las opciones sin consumidor muestran su motivo. Los cambios de restablecimiento y borrado pueden cancelarse durante diez segundos.

## Documentos

| Archivo | Uso |
|---|---|
| `Informe-Cristal-924.md` | Resultados verificables, limitaciones, hashes, fases y reversión |
| `Brechas-Competencia-Plan-Cristal924.xlsx` | Avance B01–B14 y U01–U12 |
| `SSOT.md` | Identidades, prioridades de decisión, políticas y fuentes |
| `SOP.md` | Cómo repetir cada control de integración |
| `White-Paper-Cristal-924.md` | Arquitectura, mecanismos y criterios de aceptación |
| `F8-Guia.md` y `F8-Informe-vacio.md` | Procedimiento y hoja de resultados para el Xiaomi |
