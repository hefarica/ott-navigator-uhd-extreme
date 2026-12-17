# Upscale-A-Video — auditoría de capacidad de ejecución (uso no comercial)

Fecha: **2026-12-12** (America/Bogota). Alcance: host local Windows y VPS APE
(`iptv-ape.duckdns.org` / `178.156.147.234`). Objetivo: decidir si el entorno
puede **ejecutar** Upscale-A-Video sin integrarlo, sin descargar pesos y sin
instalar nada.

## Veredicto: **BLOCKED**

No hay una GPU NVIDIA/CUDA disponible en el host local y el VPS APE no es
alcanzable desde este host para verificarlo. Además, el host local no tiene
Python/PyTorch/diffusers/RAFT instalados, solo 5,43 GB libres y no tiene los
pesos. **No se declara ninguna mejora audiovisual**; esta auditoría solo mide
capacidad de ejecución.

### Carencias exactas (bloqueantes)

| # | Carencia | Evidencia | ¿Qué falta exactamente? |
| --- | --- | --- | --- |
| 1 | GPU NVIDIA / CUDA local | Solo `Intel(R) UHD Graphics`; `nvidia-smi` y `nvcc` no existen. El código de inferencia lanza `ValueError('Currently support CUDA only.')` si no hay GPU CUDA. | GPU NVIDIA con driver CUDA. Sin ella no se puede ejecutar el script upstream. |
| 2 | VRAM | 0 VRAM NVIDIA. Los reportes upstream de `sczhou/Upscale-A-Video` muestran OOM por defecto en A40 48 GB y RTX A6000 48 GB; un usuario reporta ~24 GB solo con tuning agresivo (`--tile_size 96`, `-n 50`, `-s 10`). | GPU con ≥24 GB VRAM para el modo muy degradado/tuneado; ≥48 GB para el modo por defecto. No disponible. |
| 3 | Disco local | `C:` 475,42 GB total, **5,43 GB libres**. Solo el modelo LLaVA-1.5-13B opcional (que el script descarga por defecto) ocupa **26,16 GB** en sus ficheros actuales (HF tree: 9.948.728.430 + 9.904.165.024 + 6.241.920.065 + 62.936.701 bytes), antes de PyTorch/CUDA y del zip de Upscale-A-Video. | Liberar decenas de GB o usar otro volumen. Con 5,43 GB no cabe ni LLaVA ni el entorno+pesos de UAV. |
| 4 | Python / PyTorch / diffusers / RAFT | Solo Python **3.12.10** y **3.14.2**; el repo pide Python 3.9 y `torch==2.0.1` (PyPI publica wheels `cp38`, `cp39`, `cp310`, `cp311`; ninguna para 3.12/3.14). `torch`, `diffusers`, `transformers`, `accelerate` y `raft` no están instalados en ninguno de los dos intérpretes. | Un intérprete compatible (3.9/3.10/3.11) y el entorno de `requirements.txt`; no instalado por falta de autorización. |
| 5 | Pesos UAV | No hay `pretrained_models/upscale_a_video` local ni pesos UAV en la caché HF (solo whisper/bge). El README solo ofrece `upscale_a_video.zip` por Google Drive; **no se descargó**. | Descargar y extraer el zip oficial (pesos UAV + VAE/UNet/text encoder/scheduler/propagator) y, si se usa el modo por defecto, el modelo LLaVA-1.5-13B (~26,16 GB). No autorizado en esta tarea. |
| 6 | VPS APE | DNS `iptv-ape.duckdns.org` → `178.156.147.234`; TCP 22/80/443 en **TIMEOUT**; SSH BatchMode **exit 255** (Connection timed out); HTTPS **timeout 12 s**. | Acceso de red/SSH al VPS APE. Sin él no se puede verificar GPU/VRAM/CPU/RAM/disco/Python/pesos del servidor; no se afirma nada sobre su hardware. |

## 1. Host local — evidencia

### 1.1 Sistema y CPU

```text
Windows 11 Home Single Language 10.0.26200 (64 bits)
Acer Aspire AL15-72P
Intel(R) Core(TM) i7-13620H — 10 cores / 16 logical processors, 2400 MHz
RAM total: 16.890.322.944 bytes ≈ 15,73 GiB
```

### 1.2 GPU

```text
Win32_VideoController:
  Name         : Intel(R) UHD Graphics
  AdapterRAM   : 2147479552 (shared; no VRAM dedicada NVIDIA)
  DriverVersion: 31.0.101.5592
  Status       : OK

nvidia-smi : NOT FOUND
nvcc       : NOT FOUND
```

No hay GPU NVIDIA, ni driver CUDA, ni toolkit CUDA. La única GPU es Intel UHD
(gráficos integrados). El script `inference_upscale_a_video.py` comprueba
`torch.cuda.device_count()` y **aborta** si es 0:

```python
if torch.cuda.device_count() >= 2: ...
elif torch.cuda.device_count() == 1: ...
else:
    raise ValueError('Currently support CUDA only.')
```

### 1.3 Disco

```text
C:  475,42 GB total   5,43 GB libres
```

No hay otros volúmenes de datos. El espacio libre es insuficiente para el
entorno y los pesos (ver §3/§4).

### 1.4 Python y paquetes

```text
py -0p:
  -V:3.14 *  C:\Users\HFRC\AppData\Local\Programs\Python\Python314\python.exe
  -V:3.12    C:\Users\HFRC\AppData\Local\Programs\Python\Python312\python.exe

Python 3.12.10 (default `python`)
Python 3.14.2  (`python3` desde WindowsApps)
```

No hay Python 3.9/3.10/3.11. Sonda de imports:

```text
python312: torch=False diffusers=False transformers=False raft=False
python314: torch=False diffusers=False transformers=False
```

Paquetes relevantes de Python 3.12: `av==19.0.2`, `huggingface_hub==2.4.0`,
`numpy==2.5.4`, `onnxruntime==1.31.1`; **no** hay `torch`, `torchvision`,
`diffusers`, `transformers`, `accelerate`, `xformers`, `decord`, `timm`,
`omegaconf` ni `raft`.

Python 3.14 solo tiene `numpy==2.3.5` entre los relevantes.

### 1.5 Pesos locales

```text
~/.cache/huggingface/hub:
  models--gpahal--bge-m3-onnx-int8       559,8 MB
  models--Systran--faster-whisper-base   141,0 MB
  models--Systran--faster-whisper-small  463,7 MB
  models--Systran--faster-whisper-tiny    74,6 MB
  (no hay modelos Upscale-A-Video / RAFT / LLaVA)

Búsqueda de *.pth/*.pt/*.ckpt/*.safetensors en el workspace: 0 resultados.
```

### 1.6 FFmpeg

```text
ffmpeg version 8.0.1-full_build (gyan.dev)
configuración con --enable-cuda-llvm/--enable-nvenc/--enable-cuvid (build),
pero sin GPU NVIDIA el filtrado/decodificación CUDA no es utilizable.
```

FFmpeg no es el bloqueante: existe, pero no sustituye la GPU ni PyTorch.

## 2. VPS APE — evidencia y límite

No se tocó APE/Canary/player/studio. Solo se intentó lectura de sistema:

```text
Resolve-DnsName iptv-ape.duckdns.org -> A 178.156.147.234

TCP 178.156.147.234:22  -> TIMEOUT (4000-5000 ms)
TCP 178.156.147.234:80  -> TIMEOUT
TCP 178.156.147.234:443 -> TIMEOUT

ssh -o BatchMode=yes -o ConnectTimeout=12 hetzner-iptv \
  'echo HOST=$(hostname); ...'
ssh: connect to host 178.156.147.234 port 22: Connection timed out
ssh exit=255

Invoke-WebRequest https://iptv-ape.duckdns.org/ -TimeoutSec 12
-> timeout (12 s)
```

Conclusión del servidor: **NO VERIFICABLE**. No se puede afirmar que el VPS APE
tenga o no GPU, VRAM, CPU, disco, Python, PyTorch, diffusers, RAFT o pesos. La
carencia exacta es **acceso de red/SSH al VPS APE**. No se usó ninguna clave ni
host alternativo; no se modificó nada en el servidor.

## 3. Requisitos reales de Upscale-A-Video (fuente upstream)

Repositorio: <https://github.com/sczhou/Upscale-A-Video> (rama `master`).

- README: Python 3.9 + `pip install -r requirements.txt`; pesos descargados
  **solo** desde Google Drive y colocados en
  `pretrained_models/upscale_a_video`.
- `requirements.txt` fija `torch==2.0.1`, `diffusers==0.16.0`,
  `transformers==4.28.1`, `accelerate==0.18.0`, `av==9.1.0`, `decord==0.6.0`,
  `xformers>=0.0.20`, `timm==0.4.12`, `numpy==1.24.3`, entre otros.
- `inference_upscale_a_video.py`: **solo CUDA**; usa `torch.float16`; carga
  UAV desde `./pretrained_models/upscale_a_video`; RAFT desde
  `propagator/raft-things.pth`; por defecto carga LLaVA (salvo `--no_llava`).
- LLaVA por defecto: `configs/CKPT_PTH.py` →
  `liuhaotian/llava-v1.5-13b`; el script lo descarga automáticamente en el modo
  por defecto. Es opcional con `--no_llava`, pero el modo por defecto lo requiere.

### VRAM reportada por usuarios upstream (no medida local)

Issue #31 «Minimum requirements for inference»
(<https://github.com/sczhou/Upscale-A-Video/issues/31>):

- A40 48 GB: OOM con el modo por defecto.
- RTX A6000 48 GB: OOM; el error muestra un intento de reservar 50,59 GiB con
  47,53 GiB de capacidad.
- Usuario posterior: «40GB fails too».
- Un usuario consigue encajar ~24 GB con `--tile_size 96`, `-n 50`, `-s 10`,
  `--perform_tile`, `--color_fix None` y LLaVA 8-bit; el propio autor lo
  describe como calidad degradada/«terrible».
- Issue #23: RTX 4090 24 GB OOM con el vídeo de ejemplo.

Esto es evidencia de terceros, no una medición de este host; se usa solo para
dimensionar VRAM. El README no publica un mínimo oficial.

## 4. Disponibilidad de pesos

| componente | disponibilidad | estado local | licencia/condición |
| --- | --- | --- | --- |
| Pesos UAV (`upscale_a_video.zip`) | Google Drive del autor: <https://drive.google.com/drive/folders/1O8pbeR1hsRlFUU8O4EULe-lOKNGEWZl1> (zip `upscale_a_video.zip` listado) | **no descargado**; no existe `pretrained_models/upscale_a_video` | el repo solo declara S-Lab 1.0 para el proyecto; **no hay LICENSE separada para el zip de pesos** |
| RAFT `raft-things.pth` | incluido en el zip de UAV (no se ha descargado) | ausente | RAFT upstream: BSD-3-Clause |
| LLaVA-1.5-13B (opcional/por defecto) | Hugging Face `liuhaotian/llava-v1.5-13b`, ~26,16 GB en 3 shards + proyector | ausente | pesos: **Llama 2 Community License**; código LLaVA: Apache-2.0 |
| CLIP ViT-L/14-336 (para LLaVA) | Hugging Face `openai/clip-vit-large-patch14-336` | ausente | código OpenAI CLIP: MIT; la model card de HF no repite la licencia |
| PyTorch 2.0.1 | PyPI/upstream | no instalado | BSD-3-Clause |
| diffusers 0.16.0 | PyPI/upstream | no instalado | Apache-2.0 |
| transformers 4.28.1 | PyPI/upstream | no instalado | Apache-2.0 |
| xformers >=0.0.20 | PyPI/upstream | no instalado | BSD-3-Clause |

**Tamaño del zip UAV:** no se midió porque implicaría descargar el peso; la
disponibilidad del zip está verificada por el listado de Google Drive. No se
descargó ningún byte de pesos.

## 5. Licencias

- **Código Upscale-A-Video:** NTU **S-Lab License 1.0**. El texto permite
  «redistribution and use for non-commercial purpose» y exige contactar al autor
  para uso comercial. El owner declara uso no comercial ⇒ esta licencia es
  compatible con el uso declarado. No se redistribuye el código.
- **RAFT:** BSD-3-Clause (repo `princeton-vl/RAFT`; el código RAFT incluido en
  UAV es BSD-3).
- **PyTorch:** BSD-3-Clause (LICENSE upstream).
- **diffusers:** Apache-2.0; **transformers:** Apache-2.0.
- **xformers:** BSD-3-Clause (LICENSE upstream).
- **LLaVA:** código Apache-2.0; pesos LLaVA-1.5-13B bajo **Llama 2 Community
  License** (no es una licencia permisiva genérica; permite uso no comercial y
  tiene condiciones de uso aceptable).
- **CLIP:** código MIT; los pesos CLIP se distribuyen desde OpenAI/HF sin una
  declaración de licencia específica en la model card de HF.
- **Pesos UAV:** el repositorio **no incluye un LICENSE para el zip de pesos**;
  solo declara S-Lab 1.0 para el proyecto. Para uso privado no comercial la
  declaración del owner + S-Lab es la base, pero **la licencia de los pesos
  derivados (VAE/UNet/text encoder) no está declarada de forma independiente**.
  Si se redistribuyeran o se usaran comercialmente, hace falta confirmación por
  escrito del autor y revisión de los términos del modelo base. No es el
  bloqueante actual (el uso es no comercial y privado), pero queda como
  condición documentada.

## 6. Qué haría falta para pasar a VIABLE (sin ejecutar ahora)

1. GPU NVIDIA con **≥24 GB VRAM** para el modo muy tuneado; **≥48 GB** para el
   modo por defecto (según issues upstream), con driver CUDA.
2. **≥60 GB libres** aproximadamente para Python/PyTorch + zip UAV + LLaVA si se
   usa el modo por defecto; o **≥30 GB** con `--no_llava` y pesos UAV (el
   tamaño exacto del zip UAV no se midió). No se ha liberado ni instalado nada.
3. Python 3.9/3.10/3.11 y `pip install -r requirements.txt` (requiere
   autorización; no ejecutado).
4. Descargar el zip de pesos UAV desde Google Drive y extraerlo en
   `pretrained_models/upscale_a_video` (requiere autorización; no ejecutado).
5. Para el modo por defecto, descargar LLaVA-1.5-13B y CLIP (o usar
   `--no_llava`); RAM/VRAM adicional.
6. Acceso SSH/red al VPS APE para auditar su hardware; hoy no responde.

## 7. Límites de esta auditoría

- No se descargaron pesos ni se instaló nada (ni Python, ni PyTorch, ni
  diffusers, ni RAFT). No se modificó APE/Canary/player/studio.
- No se ejecutó Upscale-A-Video: no hay GPU/CUDA ni pesos. No se mide calidad,
  velocidad, PSNR/SSIM ni mejora audiovisual alguna.
- El VPS APE no fue auditable (timeout); no se infiere su hardware a partir de
  la ausencia de respuesta.
- Los requisitos de VRAM son reportes de usuarios upstream, no mediciones
  locales; el README no publica un mínimo oficial.
- El tamaño del zip oficial de pesos no se midió para no descargarlo. El tamaño
  de LLaVA sí se obtuvo de la API de Hugging Face (metadatos, sin descargar).

## 8. Comandos ejecutados (resumen reproducible)

Local:

```powershell
nvidia-smi
nvcc --version
Get-CimInstance Win32_VideoController |
  Select-Object Name,AdapterRAM,DriverVersion,Status
Get-CimInstance Win32_Processor |
  Select-Object Name,NumberOfCores,NumberOfLogicalProcessors,MaxClockSpeed
Get-CimInstance Win32_ComputerSystem |
  Select-Object Manufacturer,Model,TotalPhysicalMemory
Get-CimInstance Win32_LogicalDisk -Filter "DriveType=3" |
  Select-Object DeviceID,Size,FreeSpace
py -0p
python --version
python -m pip list --format=freeze
python -c "import importlib.util as u; print(bool(u.find_spec('torch')), bool(u.find_spec('diffusers')), bool(u.find_spec('transformers')), bool(u.find_spec('raft')))"
Get-ChildItem "$env:USERPROFILE\.cache\huggingface\hub" -Directory
```

VPS APE (solo lectura; no se ejecutó nada en el servidor):

```powershell
Resolve-DnsName iptv-ape.duckdns.org
Test-NetConnection 178.156.147.234 -Port 22
ssh -o BatchMode=yes -o ConnectTimeout=12 hetzner-iptv "hostname; uname -a; nproc; free -h; df -h /; lspci; command -v nvidia-smi; python3 --version"
```

Fuentes de requisitos/pesos/licencias (solo metadatos, sin descargar pesos):

```text
https://raw.githubusercontent.com/sczhou/Upscale-A-Video/master/README.md
https://raw.githubusercontent.com/sczhou/Upscale-A-Video/master/LICENSE
https://raw.githubusercontent.com/sczhou/Upscale-A-Video/master/requirements.txt
https://raw.githubusercontent.com/sczhou/Upscale-A-Video/master/inference_upscale_a_video.py
https://api.github.com/repos/sczhou/Upscale-A-Video/issues/31
https://drive.google.com/drive/folders/1O8pbeR1hsRlFUU8O4EULe-lOKNGEWZl1
https://huggingface.co/api/models/liuhaotian/llava-v1.5-13b/tree/main
https://pypi.org/pypi/torch/2.0.1/json
```

No se descargó ningún peso ni se instaló ningún paquete. El VPS no respondió, por
lo que sus comandos no llegaron a ejecutarse.

