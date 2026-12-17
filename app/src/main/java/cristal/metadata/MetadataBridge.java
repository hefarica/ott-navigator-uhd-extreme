package cristal.metadata;

import android.app.Activity;
import com.hfrc.ottnavigator.lab.Arranque;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import cristal.metadata.CatalogStore.State;
import cristal.metadata.CristalMetadata.Action;
import cristal.metadata.CristalMetadata.Preview;
import cristal.metadata.CristalMetadata.Profile;

/** Interfaz Android para catálogo privado. El reproductor solo lee instantáneas inmutables. */
public final class MetadataBridge {
    private static final int REQUEST = 19023;
    private static final Object LOCK = new Object();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile boolean started;
    private static volatile State state;
    private static volatile String active;
    private static volatile String problem;
    private static CatalogStore store;

    public static volatile Runnable onChange;

    private MetadataBridge() {}

    private static void changed() {
        Runnable listener = onChange;
        if (listener == null) return;
        try { listener.run(); }
        catch (Exception ignored) { /* La instantánea ya está publicada. */ }
    }

    /** Comienza la lectura una sola vez, sin abrir archivos en el hilo de video. */
    public static void prepare(Context context) {
        if (started) return;
        synchronized (LOCK) {
            if (started) return;
            Context app = context.getApplicationContext();
            Arranque.init(app);
            IO.execute(() -> initialize(app));
            started = true;
        }
    }

    @SuppressWarnings("deprecation")
    private static void initialize(Context app) {
        try {
            int build = app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionCode;
            byte[] old = CatalogStore.bytes(app.getAssets().open("lab-3.json"));
            byte[] contours = CatalogStore.bytes(app.getAssets().open("contours.json"));
            byte[] visual = CatalogStore.bytes(app.getAssets().open("qa917/visual.json"));
            try {
                store = new CatalogStore(app.getNoBackupFilesDir(), build, old, contours, visual,
                        CatalogStore.bytes(app.getAssets().open("lab_bulletproof/lab-4.json")),
                        CatalogStore.bytes(app.getAssets().open("lab_bulletproof/contours-4.json")),
                        CatalogStore.bytes(app.getAssets().open("lab_bulletproof/lut.bin")));
            } catch (java.io.IOException | IllegalArgumentException invalidLab4) {
                // The old constructor validates its own pins and cannot accept a LAB 4 catalogue.
                store = new CatalogStore(app.getNoBackupFilesDir(), build, old, contours, visual);
            }
            state = store.load();
            if (state == null || state.data == null) seed(app);
        } catch (Exception rejected) {
            problem = store == null ? "Versión o recursos de imagen incompatibles"
                    : "Catálogo guardado inválido. Importá otro archivo.";
            state = new State(null,false);
        }
        changed();
    }

    /** Catálogo JSON de origen (assets/metadata/catalogo.json): fuente de ajustes por defecto.
     *  Solo se instala si LAB 4 está activo; cualquier fallo deja los ajustes integrados. */
    private static void seed(Context app) {
        try {
            byte[] json = CatalogStore.bytes(app.getAssets().open("metadata/catalogo.json"));
            CristalMetadata m = CristalMetadata.parse(json);
            if (!verified(m)) { android.util.Log.i("UHDSYNC", "seed en espera: LAB 4 inactivo"); return; }
            CatalogStore.Pending p = store.prepare(m, m.viewer.profile, true);
            try { state = p.commit(); } finally { p.close(); }
            android.util.Log.i("UHDSYNC", "seed catalogo.json profiles=" + m.profiles.size() + " viewer=" + m.viewer.profile);
        } catch (Exception e) {
            android.util.Log.w("UHDSYNC", "seed omitido: " + e.getMessage());
        }
    }

    public static CristalMetadata current(Context context) {
        prepare(context);
        State saved = state;
        CristalMetadata candidate = saved == null ? null : saved.active();
        return candidate != null && verified(candidate) ? candidate : null;
    }

    private static boolean verified(CristalMetadata candidate) {
        return !candidate.base.isLab4() || (Arranque.current() != null && Arranque.current().labActive);
    }

    public static Profile select(CristalMetadata m, String nativeId, int height, double fps) {
        return CatalogStore.select(m,nativeId,height,fps);
    }

    public static void playing(String id) {
        synchronized (LOCK) { active = id; }
    }

    public static String status(Context context) {
        prepare(context);
        State saved = state;
        if (saved == null) return "Comprobando catálogo JSON…";
        if (problem != null) return problem;
        if (saved.data == null) return "Sin catálogo JSON · ajustes integrados";
        if (saved.enabled && !verified(saved.data))
            return "Catálogo en espera · " + Arranque.summary();
        String selected = saved.enabled ? saved.data.viewer.profile : "desactivado";
        String id = active;
        return "JSON · " + saved.data.profiles.size() + " perfiles · " + selected
                + (saved.enabled && id != null ? " · en uso " + id : "");
    }

    @SuppressWarnings("deprecation")
    public static void open(Activity host) {
        prepare(host);
        try {
            host.startActivityForResult(picker(Intent.ACTION_OPEN_DOCUMENT),REQUEST);
        } catch (ActivityNotFoundException absent) {
            try {
                host.startActivityForResult(picker(Intent.ACTION_GET_CONTENT),REQUEST);
            } catch (RuntimeException unavailable) {
                notice(host,"Este equipo no tiene un selector de archivos compatible.");
            }
        } catch (RuntimeException unavailable) {
            notice(host,"No se pudo abrir el selector de archivos.");
        }
    }

    private static Intent picker(String action) {
        return new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_LOCAL_ONLY,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    public static boolean onResult(Activity host, int request, int result, Intent data) {
        if (request != REQUEST) return false;
        if (result != Activity.RESULT_OK) return true;
        Uri uri = data == null ? null : data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            notice(host,"Seleccioná un documento JSON local.");
            return true;
        }
        prepare(host);
        IO.execute(() -> {
            if (store == null) { notice(host,problem); return; }
            try {
                byte[] bytes = CatalogStore.bytes(host.getContentResolver().openInputStream(uri));
                CristalMetadata candidate = store.verify(bytes);
                if (!verified(candidate)) {
                    notice(host, "LAB 4 sin verificar. Revisá el estado y volvé a importar.");
                    return;
                }
                State original = state;
                ui(host,() -> operations(host,original,candidate));
            } catch (IllegalArgumentException rejected) {
                notice(host,"JSON incompatible. Revisá versión, huellas, campos y cabeceras.");
            } catch (Exception unavailable) {
                notice(host,"No se pudo leer el JSON local. El máximo es 4 MiB.");
            }
        });
        return true;
    }

    private static void operations(Activity host, State original, CristalMetadata incoming) {
        int existing = original.data == null ? 0 : original.data.profiles.size();
        int received = incoming.profiles.size();
        String[] labels = {"Conservar y agregar nuevos", "Combinar y priorizar recibidos", "Reemplazar todo"};
        Action[] actions = { Action.KEEP, Action.MERGE, Action.REPLACE };
        new AlertDialog.Builder(host)
                .setTitle(existing + " locales · " + received + " recibidos")
                .setItems(labels, (dialog,which) -> {
                    Action op = actions[which];
                    IO.execute(() -> {
                        Preview p = original.data == null ? null
                                : original.data.preview(incoming,op,original.enabled ? active : null);
                        ui(host,() -> confirmation(host,original,incoming,p,labels[which]));
                    });
                })
                .setNegativeButton("Cancelar",null).show();
    }

    private static void confirmation(Activity host, State original, CristalMetadata incoming,
                                     Preview p, String title) {
        int count = incoming.profiles.size();
        String details = p == null ? "0 locales · " + count + " nuevos · " + count + " finales"
                : p.existing + " locales · " + p.incoming + " recibidos · " + p.total + " finales"
                + "\n" + p.added + " nuevos · " + p.changed + " actualizados · " + p.removed + " eliminados"
                + "\n" + p.unchanged + " conservados · " + p.differing + " coincidentes con valores distintos";
        boolean allowed = p == null || p.canApply();
        if (!allowed) details += p.baseConflict ? "\nLas bases difieren. Para cambiar de base usá Reemplazar."
                : "\nEl perfil en uso cambiaría. Detené la reproducción y volvé a importar.";
        else {
            CristalMetadata intended = p != null && p.action == Action.KEEP ? original.data : incoming;
            details += "\nSelección " + intended.viewer.profile + " · modo " + intended.viewer.effectiveMode
                    + " · base " + intended.base.build;
            if (p != null) {
                if (p.headersChanged || p.httpChanged) details += "\nCambian las cabeceras de reproducción.";
                if (p.bufferChanged) details += "\nCambian los ajustes globales de reserva.";
            }
            details += "\nAl confirmar se activa el catálogo JSON.";
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(host).setTitle(title).setMessage(details)
                .setNegativeButton("Cancelar",null)
                .setNeutralButton("Opciones",(d,i) -> operations(host,original,incoming));
        if (allowed) dialog.setPositiveButton("Confirmar",(d,i) -> persist(host,original,incoming,p,null,true));
        dialog.show();
    }

    public static void profiles(Activity host) {
        prepare(host);
        IO.execute(() -> {
            State original = state;
            if (original.data == null) {
                notice(host,problem == null ? "Importá un catálogo JSON para elegir perfiles." : problem);
                return;
            }
            String[] labels = new String[original.data.profiles.size()+2];
            String[] ids = new String[labels.length];
            labels[0] = "AUTO · resolución y FPS";
            ids[0] = "AUTO";
            int i = 1;
            for (Profile p : original.data.profiles.values()) {
                ids[i] = p.id;
                labels[i++] = p.id + " · " + (p.network == null ? "" : p.network.resolution + " · "
                        + p.network.fps + " fps · ") + p.targetS + " s";
            }
            labels[i] = "Desactivar y usar ajustes integrados";
            ui(host,() -> new AlertDialog.Builder(host).setTitle(status(host))
                    .setItems(labels, (dialog,which) -> {
                        String id = ids[which];
                        String title = id == null ? "Desactivar JSON" : "Activar " + id;
                        String text = id == null ? "Se conservará el catálogo privado." : labels[which];
                        new AlertDialog.Builder(host).setTitle(title).setMessage(text)
                                .setPositiveButton("Confirmar",(d,n) ->
                                        persist(host,original,original.data,null,id,id != null))
                                .setNegativeButton("Cancelar",null).show();
                    }).setNegativeButton("Cancelar",null).show());
        });
    }

    private static void persist(Activity host, State original, CristalMetadata incoming,
                                Preview preview, String forced, boolean enabled) {
        IO.execute(() -> {
            try {
                if (state != original) throw new IllegalStateException();
                CristalMetadata result = preview == null ? incoming
                        : preview.apply(original.enabled ? active : null);
                String choice = forced == null ? result.viewer.profile : forced;
                try (CatalogStore.Pending pending = store.prepare(result,choice,enabled)) {
                    synchronized (LOCK) {
                        if (state != original) throw new IllegalStateException();
                        if (preview != null) preview.apply(original.enabled ? active : null);
                        state = pending.commit();
                        problem = null;
                    }
                }
                changed();
                notice(host,status(host));
            } catch (IllegalStateException conflict) {
                notice(host,"Cambió el catálogo o el perfil en uso. Repetí la revisión.");
            } catch (Exception failure) {
                notice(host,"No se guardó el cambio. Se mantiene la configuración anterior.");
            }
        });
    }

    private static void ui(Activity activity, Runnable work) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) work.run();
        });
    }
    private static void notice(Activity host, String text) {
        ui(host,() -> Toast.makeText(host,text,Toast.LENGTH_LONG).show());
    }
}
