# Cristal 924AP · Referencia técnica de la entrega

Vigencia de esta revisión, 16 de diciembre de 2026. El código se identifica por `8672125` en `lab/cristal-924`. La tabla de huellas completa figura en `Informe-Cristal-924.md` y `evidence/924/AUTO.txt`. Para contrastar una copia, el SHA-256 esperado de la APK es `d64e8b89dfdaa4208a3143dee25fd3057872cd1f3e37cf3d81296083178fcb1c`.

## Identidad y configuración

| Dato | Fuente aplicable | Criterio |
|---|---|---|
| Paquete instalado | Manifiesto firmado y PackageManager | `com.hfrc.ottnavigator.cristal924`, 90524, 924AP |
| Base del generador | `scripts/flujo924/migrar.py` y `huellas.json` | Archivo 923AP exacto, versión de referencia 90523 |
| Certificado | `LabIdentity.java`, `empaquetar.py`, `Firma-924.txt` | SHA-256 del certificado de laboratorio completo. Una discrepancia detiene la firma |
| Contenido instalado | `LabIdentity.payload` y `identidad.json` | Huellas por entrada ordenada, excluyendo firmas e identidad para evitar autorreferencia |
| Arranque | `AndroidAnatomySource`, `AnatomySelfScan`, `Arranque` y `LabBoot.signed` | La aceptación requiere coincidencia de paquete, certificado, contenido, LAB, LUT y contornos |
| Perfil activo | `LabStore`, `Lectura4`, `TomaDna` | 12 perfiles firmados. Se conserva la selección manual y la ruta histórica de respaldo |
| Catálogo adicional | `CatalogStore.verify`, `CristalMetadata.Base` y `MetadataBridge.current` | El esquema dinámico admite LAB 4 de 90524 con las huellas correctas. Prohibida la mezcla de familias. Ver `evidence/924/Catalogos.md` |
| Preferencias | `SettingsStore.kt` y `Ajustes924.kt` | Almacén compartido de ajustes dentro de la instalación. Los valores de otra APK permanecen en su paquete |
| Guía | `IngestController` y `EpgRepository` | Cuenta activada en la APK. SQLite local por cuenta, sin trasladar el perfil del PC |

El Excel de seguimiento de brechas no emite JSON de reproducción. La migración toma la configuración firmada de entrada, conserva el contenido de los doce perfiles y genera LAB, contornos y huellas en `scripts/flujo924/lab`. El archivo de controles del generador histórico y su VBA no fueron modificados en esta compilación.

## Prioridades de reproducción

| Decisión | Regla | Código o configuración |
|---|---|---|
| Códec | HEVC, AV1 y AVC, en ese orden, condicionados por el equipo | `LabBoot.resolve` y política del LAB |
| Ruta de entrega | LL-HLS, DASH-LL, HLS fMP4, HLS TS y MPEG-TS. Depende de manifiesto, lector y soporte disponible | `apk_policy.playback.fallback_ladder` y `KrystalDeliverySelector` |
| Reserva | Perfil de catálogo, regla LAB o valor nativo según disponibilidad. Respetar techo y variabilidad de la señal | `Flujo.kt`, `DecisionFlujo.target`, `LiveReserve`, `Wire.configure` y `Wire.tune` |
| Sincronía | Banda 15 ms, umbrales 120 y 400 ms, 5 s de espera, reserva de seguridad de 1 s, máximo 1,03 y paso 0,01 | `av_sync`, `AvSyncGuard`, `OutputClocks` |
| Control de audio | Solo el ajuste manual se recuerda por canal. El automático se valida por generación y se aplica en PCM16 | `Flujo.startAv`, `ChannelAudioSync` y `SlewPcm` |
| Imagen | La sincronía no ordena cambiar códec ni LUT ni saltar cuadros. La solicitud de cadencia conserva la resolución | `AudioSync`, `MatchCadence` y `Cadence924` |
| Actualización | 21.600 s con cobertura y 900 s sin datos o ante error. Ventana prospectiva de 43.200 s | `GuidePolicy` y `EpgRepository.schedule` |

Los tiempos reales y las capacidades activas provienen de las muestras del equipo. Los valores configurados y los ensayos de laboratorio se identifican por separado.
