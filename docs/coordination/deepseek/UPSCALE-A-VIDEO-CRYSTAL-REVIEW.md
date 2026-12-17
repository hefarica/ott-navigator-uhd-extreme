# Upscale-A-Video → Crystal / APE: evaluación de adaptación

Fecha: 2026-12-12. Fuente: Repo-Cortex `sczhou-upscale-a-video-54c037b1`
(commit registrado `10ca1d751cad25b8ac0b9b0cab415a82d9df1ac6`, índice
`cf09a660…75cf`). **Referencias léxicas, no código completo ni HEAD actual.**

## 1. Qué se recuperó de Repo-Cortex

- **Licencia:** `LICENSE` — **S-Lab License 1.0**, “use for non-commercial purpose”.
  Copyright 2023 S-Lab.
- **Arquitectura:** README “Temporal-Consistent Diffusion Model for Real-World Video
  Super-Resolution”; 99 archivos de código, 19.285 líneas; hotspots
  `models_video/diffusers_attention.py`, `pipeline_upscale_a_video.py`,
  `unet_blocks.py`, `temporal_module.py`, `attention.py`.
- **Flujo óptico:** `models_video/RAFT/raft.py`, `flow_warp` en
  `models_video/propagation_module.py`; `coords_grid`/`initialize_flow` en RAFT.
- **Propagación temporal:** `models_video/propagation_module.py` (warpeo por flujo),
  `models_video/temporal_module.py` y `models_video/unet_video.py`
  (`TemporalModule3D`/3D UNet).
- **Restauración/SR:** pipeline de difusión + VAE + UNet; no es un filtro de un solo
  frame y no está pensado para un TV box de 2 GB.

## 2. Decisión de licencia (actualizada 2026-12-12)

El owner declara este proyecto **no comercial**. La S-Lab License 1.0 permite
redistribución y uso **no comercial** en fuente/binario con estas condiciones:
conservar copyright/licencia/disclaimer; no usar nombres de S-Lab para endosar;
cualquier uso comercial requiere permiso de los autores. Por tanto:

- Se permite integrar el **componente servidor no comercial** con aviso de licencia.
- No se puede vender, empaquetar como producto comercial ni endosar a S-Lab.
- Los pesos/modelos de terceros (Stable Diffusion/VAE/LLaVA/RAFT) tienen sus
  propias licencias y deben auditarse antes de descargarlos.
- La APK comercializada no incluye el modelo; el componente queda separado y
  documentado como no comercial.

No se ha ejecutado aún: la máquina local no tiene GPU (`nvidia-smi` ausente) ni
PyTorch instalado; disco libre ~5,5 GB. La inferencia real requiere servidor/GPU.


## 3. Qué es adaptable (concepto, no copia)

1. **Historial temporal con compensación de movimiento**: estimar un campo de
   movimiento propio (block matching), warpear el frame anterior y mezclar solo con
   confianza; reiniciar en scene-cut.
2. **Confianza/oclusión**: no propagar píxeles sin correspondencia; fallback al frame
   actual.
3. **Presupuesto adaptativo**: el historial solo si el frame cabe en el presupuesto
   (FrameBudgetController ya existe); si no, hold_native.
4. **Server-first**: difusión/restauración pesada solo en servidor APE con licencia
   explícita; nunca recompresión de la señal en vivo ni 8K inventado.

## 4. Qué NO se puede afirmar

- No hay mejora audiovisual medida en Crystal: **0** integraciones y **0** frames
  procesados.
- No hay GPU/modelo/pesos ni licencia comercial; no se ejecutó Upscale-A-Video.
- No se sustituye Canary; Canary sigue como SSOT y no se toca.
- Los glifos/identidad visual y la certificación de dispositivos no se relacionan con
  esta evaluación.

## 5. Próximo paso medible (t134)

Prototipo **clean-room** en `tools/ape/`:
- secuencia sintética con movimiento + ruido;
- block matching propio + warp + mezcla con confianza + scene-cut;
- métricas PSNR/temporal variance frente a baseline sin historial;
- salida JSON + MD; sin integrar en APK/Crystal hasta medir y decidir licencia/GPU.

**No se declara mejora real hasta que t134/t135 midan y verifiquen.**
