# Inicio temático para televisión

**Rama de evaluación** · Incluye la recuperación del piloto 39. La APK 39 instalada en el Xiaomi conserva el inicio clásico y la 31 sigue disponible como retorno.

## Recorrido con el mando

En **Ajustes → Pantalla principal → Temática**, selecciona uno o varios temas y guarda. Se puede volver a **Clásica** en esa misma ventana. La configuración inicial conserva la pantalla clásica.

- Selecciona fútbol, otros deportes, películas, series, noticias, infantil, cultura o música. **Para ti** reúne lo elegido.
- Elige Automática, 4K UHD, Full HD o HD. La preferencia ordena las señales anunciadas para el mismo evento. Solo el decodificador confirma el formato recibido.
- Recorre las tarjetas para conocer los equipos, el programa y las señales disponibles. **Señales** permite elegir canal y **Ver canal** utiliza el reproductor actual. El foco por sí solo nunca abre otro vídeo.
- **Mis temas** vuelve a las preferencias. Si la guía no entrega un evento válido, se mantiene el acceso a la lista de canales.

## Límites y actualización

En una pantalla horizontal, la portada utiliza la información de programación en memoria, consulta XMLTV por bloques y puede completar la selección con un máximo de tres consultas breves. La ventana de consulta cubre las próximas ocho horas y se filtra por el horario de emisión. La portada vuelve a calcularse al cambiar el programa. La consulta se renueva en un máximo de dos horas si la portada sigue en primer plano sin reproducción. Una respuesta sin eventos se revisa a los cinco minutos. La instantánea se invalida por catálogo y permanece en memoria. El envío de cambios desde el servidor necesitaría una interfaz del proveedor.

Las imágenes salen de la guía y de los campos opcionales de metadatos `artwork`, `home_team`, `away_team`, `home_badge` y `away_badge`. Cuando falte una imagen, se usa un recurso local, las iniciales de los equipos o el logo disponible. La portada limita las imágenes a las tarjetas visibles con memorias caché separadas. Los eventos de la [demostración HTML](prototipos/Inicio-Tematico.html) son ficticios y no forman parte de los datos de la APK.

## Qué está comprobado

La compilación con el motor de la 39 completó las 15 tareas de prueba y el ensamblado de depuración en Windows. Hubo 1.117 aprobaciones, 26 omisiones y cero fallos. Siguen pendientes la navegación y el rendimiento de la portada en el Xiaomi, la cobertura real de la guía, la disponibilidad de escudos e imágenes del proveedor y las pruebas con otros dispositivos. Para evitar una regresión, el televisor de uso diario queda en el [piloto de directo](CONTINUIDAD-EN-DIRECTO.md).
