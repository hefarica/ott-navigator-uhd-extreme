# DS-06 — solicitud de enmienda de APK (ECA34 congelado)

Fecha UTC: 2026-12-12T05:0x. Operador: DeepSeek. Estado: **esperando enmienda DS-06**.
No se instala nada nuevo bajo DS-06 hasta que el hash autorizado coincida.

## Candidato congelado (nuevo, inmutable)

- Ruta interna:
  `docs/coordination/deepseek/DS-06-20261212/frozen/uhd-extreme-home-candidate-ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895.apk`
- Copia compartida:
  `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\DS-06-20261212\uhd-extreme-home-candidate-ECA34.apk`
- Bytes: **2.531.175**
- SHA-256: **ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895**
- Firma: v1/v2 válidas; certificado `e1885ea2…c9d4029`.
- Ya instalado en `emulator-5568`; coincide con el `base.apk` leído (2.531.175 / ECA34).

## Por qué se pide enmienda

La orden DS-06 fijó el APK `632D` (2.516.487 B). Ese archivo se perdió al sustituirse
durante las iteraciones de iconos y no está en ninguna copia recuperable (checkout, bandeja,
Downloads, temporales, shadow copies, File History, Recycle Bin). El usuario verificó
independientemente `ECA34` y pidió congelar/autorizar el candidato más reciente.

## Petición exacta

Sustituir en la orden DS-06 el pin `632D` por:

```text
APK: C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\DS-06-20261212\uhd-extreme-home-candidate-ECA34.apk
SHA-256: ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895
BYTES: 2531175
```

o restaurar `632D` con sus bytes exactos. Hasta entonces, `capture_candidate.ps1` no se ejecuta
bajo DS-06 y el ACK queda `PREFLIGHT_BLOCKED`.

## Estado de la presentación

La captura previa de ECA34 en `emulator-5568` existe y conserva PNG/XML; el verificador falla
en los 13 nodos semánticos de icono, no en la composición visual. Tras la enmienda, el orden es:
corregir esos nodos, medir 1280×900, DPAD/BACK/foco y luego multirresolución.
