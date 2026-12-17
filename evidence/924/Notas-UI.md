# Guía y navegación de Cristal 924

## Alcance

En la base 923, `OriginalHome.kt` abre `CrystalTv` cuando la pantalla está en horizontal y tiene al menos 600 dp de ancho. El cambio cubre la interfaz de TV que sigue esa ruta. La pantalla vertical y los paneles reducidos mantienen sus controles propios. El código está en `app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/`.

## Guía

En la lista de canales, cada fila muestra el programa de la hora elegida y el siguiente cuando la fuente los ofrece. Pulsa derecha para pasar de canales a programas. Pulsa derecha de nuevo para entrar a los controles de hora, diagnóstico y ajustes. Los botones de avance y retroceso cambian una hora cada vez, hasta doce horas hacia cada lado. **Ahora** vuelve a la hora actual. En la columna de programas también se admiten las teclas de página.

Pulsa **OK** para abrir el directo. Mantén **OK** sobre una emisión terminada para acceder al archivo. Se comprueban la disponibilidad anunciada por el proveedor, la fecha y la vigencia del programa. Si faltan permisos o el horario es inválido, la pantalla explica el motivo. El repositorio comprueba de nuevo el evento recibido antes de generar la petición de archivo.

**Probar EPG** o la tecla de información muestran el estado de la descarga, la fuente y la cobertura en las 12 horas siguientes. El numerador cuenta canales con al menos un programa. El denominador suma asociados y sin asociar. La relación de canales exacta se muestra junto al porcentaje entero. **Reintentar** vuelve a solicitar la guía. **Ajustes** permite revisar el proveedor.

El reloj de consulta usa segundos UTC. La interfaz convierte la hora a la zona de la pantalla. La selección consulta un máximo de 30 vecinos y, si quedó fuera al arrastrar la lista, añade el canal seleccionado. `CrystalTv.kt` invoca `EpgRepository.guideFor` fuera del hilo de interfaz. `GuideLogic.kt` delimita la ventana y revisa el archivo.

## Navegación

- Entra a una categoría y usa arriba o abajo. Los bordes de página habilitan el bloque siguiente de 200 canales. **Cargar más** también admite clic.
- Para buscar, pulsa arriba en el primer canal, elige **Filtrar** y escribe parte del nombre o número. También se admiten Buscar y la tecla verde. **OK** cierra la edición y mantiene el filtro. La cruz lo borra.
- Desde el reproductor, **Atrás** regresa a la lista. En canales, **Atrás** cierra la edición, quita el filtro o recupera el foco del último canal de la categoría según el estado actual. **Último** lleva el foco a ese canal sin iniciar una nueva reproducción.
- **CH+** y **CH−** reproducen el siguiente y el anterior dentro de la lista disponible. Recorrer el final lleva al principio.
- `ChannelNavigation.kt` conserva la posición y el foco por proveedor y categoría mediante `ChannelNavigationViewModel`, `LazyListState` y un `Saver`. Las preferencias `lastChannelPerCategory` contienen identificadores de canal. El filtro se conserva en memoria. `CrystalCatalog.kt` conserva el orden recibido y distingue IDs aunque se repitan los nombres. `ChannelNavigator.kt` normaliza la búsqueda y calcula límites y saltos de página.

## Comprobación pendiente en el televisor

1. Asegura una categoría de más de 200 canales. Baja al menos 100 posiciones y anota el primer canal visible, el seleccionado y el desplazamiento de la lista.
2. Reproduce el canal, vuelve con Atrás y comprueba los tres datos. Repite tras alternar entre categorías, al cruzar el canal 200 y al borrar un filtro.
3. Prueba un filtro con y sin tildes en un catálogo de 28.000 canales. Verifica que conserve el orden y que CH+ y CH− respeten los resultados.
4. Comprueba el directo y el archivo de un programa terminado. Revisa los datos de **Probar EPG** con la cuenta real. Registra cobertura, carga con caché, refresco y fallos.
5. Para observar solo los contadores locales de consulta y filtro, usa `adb logcat -s CRISTALEPG:I CRISTALNAV:I`. `query_ms` mide la consulta local. `filterUiMs` registra desde la edición hasta el siguiente pulso de Compose tras filtrar. Los tiempos de presentación y los cuadros por segundo requieren una medición separada en el dispositivo.

`GuideLogicTest.kt` incluye cuatro pruebas y `ChannelNavigatorTest.kt` cinco. Son casos sintéticos de lógica. El archivo `Control-UI.txt` registra la verificación estática frente a las clases de la APK base. La aceptación de los tiempos y de la navegación requiere la prueba en pantalla.
