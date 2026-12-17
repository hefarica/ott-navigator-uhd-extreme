# Catálogos de metadatos para Cristal 924

`MetadataBridge.initialize` abre los tres recursos históricos y comprueba los de LAB 4 al margen del hilo de reproducción. `CatalogStore` conserva el constructor anterior. Su nuevo constructor comprueba además la LUT y los archivos de LAB 4. El lector anterior solo acepta combinaciones históricas válidas. `MetadataBridge.current` solo devuelve un catálogo LAB 4 si el arranque firmado ha terminado con `labActive=true`.

## Configuración del generador

Para los catálogos nuevos de la edición 924 usá `schema = cristal.metadata/2` y los siguientes campos de `base`.

| Campo | Valor |
|---|---|
| `build` | `90524` |
| `toma` | `6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f` |
| `contours` | `1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68` |
| `visual` | `6532c50fccdaa915277723264b959b13f48bd8681a761939947bfe270a6202ac` |

Las huellas de LAB 4 y de sus contornos corresponden a los archivos migrados desde 923AP, enumerados en `scripts/flujo924/huellas.json`. La huella visual corresponde a `assets/qa917/visual.json` de la 923. El catálogo conserva el esquema de cuatro campos. El lector local valida por separado `lut.bin`, con SHA-256 `81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17`.

El esquema fijo `cristal.metadata/1` mantiene sus condiciones de la 90521. El esquema dinámico mantiene la lectura de catálogos LAB 3 de 90521, 90523 y 90524 solo cuando coinciden los tres recursos históricos. Para cambiar entre ambas familias hay que reemplazar el catálogo. La aplicación mantiene el control de conflictos al combinar perfiles.

## Verificación y reversión

Desde el repositorio, después de integrar el cambio, se puede ejecutar esta prueba independiente de Android con JDK 17. Las variables `APK923` y `PRUEBA` apuntan a la APK original y a `PruebaCatalogo924.java`, respectivamente.

```sh
DIR=app/src/main/java/cristal/metadata
T=$(mktemp -d)
javac -encoding UTF-8 -d "$T" "$DIR/CristalMetadata.java" "$DIR/CatalogStore.java" "$PRUEBA"
java -cp "$T" cristal.metadata.PruebaCatalogo924 "$APK923" scripts/flujo924/lab
```

La prueba usa datos sintéticos para los perfiles, recursos históricos leídos de la APK y los bytes migrados reales. El resultado de 24 comprobaciones consta en `tests/resultado.txt`. Se cubren combinaciones válidas, rechazo de familias cruzadas, alteraciones, guardado atómico y reapertura. La prueba de JVM no ejecuta `MetadataBridge` ni el selector Android.

Para revertir el cambio de fuente, restaurar conjuntamente los tres archivos cuyas huellas previas figuran en `tests/sha256.json`. Al volver al lector histórico, los catálogos LAB 4 ya guardados quedan sin activar. Los activos originales y la 923 se mantienen sin modificaciones.
