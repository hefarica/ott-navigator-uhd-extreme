# REA fixtures v2 — solo laboratorio local

Referencia temporal explícita: 2026-12-11T20:30:00Z. Fuente de formato: https://faq.ott-nav.com/formats/m3u.

Entrada principal: rea0-v2.m3u. Contiene exactamente cuatro canales: HLS fMP4, DASH con dos Period, evento con HLS corto y radio marcada type="radio". El header vod_library es la URL de vod.m3u y max-conn="1" es una declaración, no una prueba de exclusividad de conexión.

Biblioteca separada: un type="movie" que reutiliza la misma URL HLS fMP4; #EXTVLCOPT:sub-file apunta a subs.srt, con cuatro subtítulos propios. Sub-file no se añade a los canales live. EPG nueva: cuatro canales y trece programas sintéticos.

El evento usa event-start, event-end y expires (SIN prefijo event- en expires), con UTC ISO8601. Inicio 2026-12-11T20:00:00Z; fin 2026-12-11T22:00:00Z; expiración 2026-12-12T20:30:00Z. Son metadatos; no se ha ejecutado ni probado expiración.

HLS fMP4: 12.0 s, 6 segmentos y ENDLIST. HLS corto: 12.0 s, 12 segmentos y ENDLIST. Son clips finitos, no sirven para soak ni demuestran LL-HLS. La ventana EPG/evento no amplía la duración del medio.

DASH: dos Period, [0,16) y [16,32), duración declarada total 32 s. Se repiten los mismos assets de 16 s; BaseURL=media/ relativo a dash/manifest.mpd. Los bytes de vídeo/audio no se transcodificaron. La estructura y referencias se comprobaron; decodificación/transición/reproducción en OTT original siguen UNKNOWN.

Los archivos y receipt originales se preservan. receipt-v2.json contiene sus hashes antes/después, las copias, las referencias validadas y el resultado HTTP local. La prueba HTTP, cuando está activada, enlaza exclusivamente 127.0.0.1 con puerto efímero, tiene límite de 15 s y cierra el socket. No se inició servicio permanente en 18761 ni se importó nada en la app.

La URL declarada http://10.0.2.2:18761/v2-20261211T203000Z/ está preparada para una futura importación autorizada si se sirve la carpeta original local-fixtures como raíz; no se contactó esa dirección durante la generación. El generador exige nueva carpeta de salida y fecha explícita; repetir sobre la misma carpeta falla para evitar sobrescritura. La reserva del emulador y proveedor es independiente.

Reproducción del contenido: ejecutar make_fixtures_v2.py con los mismos assets, fecha y base-url en una ubicación nueva con el mismo nombre de bundle. El recibo de ejecución y el puerto efímero varían; los M3U, MPD, SRT y XMLTV dependen de entradas explícitas. No hay descargas, ffmpeg, ADB, nuevas sesiones del proveedor ni certificación runtime.
