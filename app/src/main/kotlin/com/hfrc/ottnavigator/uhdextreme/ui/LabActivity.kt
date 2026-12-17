package com.hfrc.ottnavigator.uhdextreme.ui

import android.app.Activity
import cristal.metadata.MetadataBridge
import android.os.Bundle
import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.*
import com.hfrc.ottnavigator.uhdextreme.playback.*

/** Private, TV-focusable editor. Only a document chosen by the user can be imported. */
class LabActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var column: LinearLayout
    private fun dp(n: Int) = (resources.displayMetrics.density*n).toInt()
    private fun note(value: String, size: Float = 15f) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(if (size >= 18f) Color.rgb(163,228,255) else Color.WHITE)
        setPadding(dp(8),dp(5),dp(8),dp(5))
        column.addView(this)
    }
    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        column.addView(this)
    }
    private fun button(parent: LinearLayout, title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 14f
        isAllCaps = false
        isFocusable = true
        setTextColor(Color.WHITE)
        setOnClickListener { action() }
        fun tint(focused: Boolean) {
            background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(if (focused) 0xC4967652.toInt() else 0x54174458)
                setStroke(dp(1),if(focused) Color.WHITE else 0x4560CEE9)
            }
        }
        tint(false)
        onFocusChangeListener = View.OnFocusChangeListener { _, focused -> tint(focused) }
        parent.addView(this,LinearLayout.LayoutParams(0,dp(43),1f).apply {setMargins(4,4,4,4)})
    }
    private fun field(label: String, value: String="", secret: Boolean=false) = EditText(this).apply {
        hint = label
        setHintTextColor(0xFFA4B9C9.toInt())
        setTextColor(Color.WHITE)
        textSize = 15f
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or (if(secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        isSaveEnabled = false
        if (android.os.Build.VERSION.SDK_INT>=26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        setText(value)
        column.addView(this)
    }
    private fun checkBox(label: String, current: Boolean) = CheckBox(this).apply {
        text = label
        setTextColor(Color.WHITE)
        isChecked = current
        column.addView(this)
    }
    private fun show(message: String) {
        status.text = message + "\n" + PlaybackCoach.summary + " · " + PlaybackCoach.lastAction
        status.announceForAccessibility(message)
    }
    private fun task(job: () -> String) {
        LabStore.worker.execute {
            val result = try { job() } catch (_: Exception) {
                "No se pudo aplicar. Comprueba el archivo, el cifrado o los campos obligatorios."
            }
            runOnUiThread { if (!isFinishing && !isDestroyed) {
                show(result)
                Toast.makeText(this,result,Toast.LENGTH_SHORT).show()
            } }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        val scroller = ScrollView(this)
        column = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(22),dp(12),dp(22),dp(18))
            setBackgroundColor(0xA7091B2A.toInt())
        }
        scroller.addView(column)
        setContentView(scroller)
        window.setLayout((resources.displayMetrics.widthPixels*.86).toInt(),(resources.displayMetrics.heightPixels*.9).toInt())
        note("Laboratorio UHD    /    Imagen y continuidad",21f)
        status = note("")
        show(LabStore.notice)
        note("Cristal 924    /    Perfiles de Excel y continuidad",18f)
        val receipt = note(com.hfrc.ottnavigator.lab.Arranque.summary() + " · " + LabStore.native4 + "\n" + MetadataBridge.status(this) + "\n" + Flujo.summary)
        button(row(),Ajustes924.text("Estado de motores","Engine status")) { Motores924.open(this) }
        button(row(),Ajustes924.text("Ayuda · tres pasos","Help · three steps")) {
            android.app.AlertDialog.Builder(this)
                .setTitle(Ajustes924.text("Del Excel a la traza","From workbook to trace"))
                .setMessage(Ajustes924.text(
                    "1. Importar del Excel. Elegí el JSON de metadatos generado por el libro.\n\n" +
                    "2. Perfiles. Elegí el perfil, aplicalo y revisá Estado de motores durante la reproducción.\n\n" +
                    "3. Exportar traza. Elegí una carpeta para guardar Cristal-923-Flujo.jsonl.",
                    "1. Import from Excel. Choose the metadata JSON exported by the workbook.\n\n" +
                    "2. Profiles. Select a profile, apply it and check Engine status during playback.\n\n" +
                    "3. Export trace. Choose where to save Cristal-923-Flujo.jsonl."))
                .setPositiveButton(Ajustes924.text("Entendido","OK"),null).show()
        }
        val actions = row()
        button(actions,Ajustes924.text("Importar del Excel","Import from Excel")) { MetadataBridge.open(this) }
        button(actions,Ajustes924.text("Perfiles","Profiles")) { MetadataBridge.profiles(this) }
        button(actions,Ajustes924.text("Estado","Status")) { receipt.text = com.hfrc.ottnavigator.lab.Arranque.summary() + " · " + LabStore.native4 + "\n" + MetadataBridge.status(this) + "\n" + Flujo.summary }
        button(actions,Ajustes924.text("Exportar traza","Export trace")) {
            try {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Cristal-923-Flujo.jsonl"),923)
            } catch (_: android.content.ActivityNotFoundException) { show(Ajustes924.text("Sin selector. Habilitá Archivos y volvé a pulsar Exportar traza.",
                    "File picker unavailable. Enable Files and select Export trace again.")) }
        }
        val controls = row()
        button(controls,"Importar LAB original") {
            try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"),17)
            } catch (_: android.content.ActivityNotFoundException) {
                show("Sin selector de archivos. Usa un LAB incluido o instala un selector compatible.")
            }
        }.requestFocus()
        // Optional staging path for TV firmwares without a system DocumentsUI provider.
        // It lives inside this app's private cache, and is only consumed on user action.
        val incoming = java.io.File(cacheDir,"lab-incoming.json")
        if (incoming.isFile) {
            button(controls,"Importar del PC") {
                task {
                    LabStore.importProfile(incoming.inputStream())
                    incoming.delete()
                    LabStore.notice
                }
            }
        }
        button(controls,"Ver estado") { show(LabStore.notice+" · "+TomaDna.last) }
        button(controls,"Volver al vídeo") { finish() }
        note("La selección se aplica al canal activo y a los siguientes. Los cambios de superficie requieren volver a sintonizar.")
        val ids = listOf("AUTO")+LabPolicy.ids
        var selected = ids.indexOf(LabStore.forcedProfile).coerceAtLeast(0)
        val profile = note("Selección    " + ids[selected])
        fun switchCatalog(index:Int) {
            selected=0
            profile.text="Selección    AUTO"
            task { LabStore.choose(index,"AUTO"); LabStore.notice+" · "+TomaDna.last }
        }
        val versions = row()
        listOf(1 to "OMEGA 9.4.2",2 to "Fusión 9.4",0 to "APE 9.3").forEach { (idx,title) ->
            button(versions,title) { switchCatalog(idx) }
        }
        val toma = row()
        if(LabStore.hasToma)button(toma,"LAB 4 · TOMA 3.1") { switchCatalog(4) }
        if(LabStore.hasToma)button(toma,"TOMA 3.0 · F6 LAB PLUS") {
            switchCatalog(3)
        }
        button(toma,"Ver sello y transporte") {
            val data=TomaDna.active
            show(if(data==null) "LAB clásico seleccionado" else TomaDna.last+" · "+data.records.size+" perfiles · "+data.fields+" valores leídos\nSHA-256 "+data.sha)
        }
        val pick = row()
        fun step(dir: Int) {
            selected=(selected+dir+ids.size)%ids.size
            val rule=LabStore.policy?.rules?.get(ids[selected])
            profile.text = "Selección    " + ids[selected] + if (rule==null) " · según la señal" else
                " · entrada " + rule.height + "p · reserva " + rule.targetMs/1000 + " s · salida limitada por pantalla"
        }
        button(pick,"Anterior"){ step(-1) }
        button(pick,"Siguiente"){ step(1) }
        button(pick,"Aplicar perfil") { val id=ids[selected]; task { LabStore.choose(-1,id); LabStore.notice } }
        val modes = row()
        for ((name,cmd) in listOf("Automático" to "auto","Estabilidad" to "estable","Detalle" to "detalle")) {
            button(modes,name){ PlaybackCoach.command(cmd);show(LabStore.notice) }
        }
        if (LabStore.hasToma) {
            cristal.krystal.Lab.menu(row())
            val info = note("Grano y contornos · " + ContourLab.status)
            val contour = row()
            listOf("Original","Adaptativo 350p–4K · SDR y HDR","Suave 350p–4K · SDR y HDR").forEachIndexed { mode, title ->
                button(contour,title) {
                    info.text = "Grano y contornos · " + ContourLab.choose(this,mode)
                }
            }
            button(contour,"Ver GRAIN-X") {
                info.text = ContourLab.grainStatus + " · " + ContourLab.status
            }
        }
        note("Asistente opcional",18f)
        note("Solo envía métricas de reproducción. Usa un servicio de confianza compatible con Chat Completions. Las llamadas pueden generar costes.")
        val old = PlaybackCoach.options
        val llm = checkBox("Activar consultas de calidad al LLM",old.inference)
        val url = field("URL HTTPS completa, terminada en /chat/completions",old.url)
        val model = field("Modelo",old.model)
        val key = field(if(old.key.isEmpty()) "Clave de API" else "Clave guardada. Escribe para sustituirla","",true)
        note("Telegram    /    bot exclusivo y chat privado",18f)
        note("Durante la reproducción admite /estado, /auto, /estable y /detalle. La consulta del bot consume sus actualizaciones.")
        val notify = checkBox("Enviar avisos por Telegram",old.telegram)
        val receive = checkBox("Aceptar órdenes del titular del chat",old.receive)
        val bot = field(if(old.bot.isEmpty()) "Token del bot" else "Token guardado. Escribe para sustituirlo","",true)
        val chat = field("ID numérico de tu chat privado",old.chat)
        val save = row()
        button(save,"Guardar") {
            val current=PlaybackCoach.options
            val opt=CoachOptions(url.text.toString().trim(),model.text.toString().trim(),
                key.text.toString().trim().ifEmpty { current.key },
                bot.text.toString().trim().ifEmpty { current.bot },chat.text.toString().trim(),
                llm.isChecked,notify.isChecked,receive.isChecked)
            key.text.clear()
            bot.text.clear()
            task { PlaybackCoach.save(opt); "Ajustes cifrados guardados" }
        }
        val clearTitle = Ajustes924.text("Desactivar y borrar claves","Disable and delete credentials")
        button(save, clearTitle) {
            val expected = PlaybackCoach.options
            Confirmar924.ask(this, clearTitle, Ajustes924.text(
                "Se desactivarán el asistente y Telegram. Se eliminarán las claves y los datos de conexión guardados.",
                "Disable the assistant and Telegram. Delete their saved credentials and connection details.")) {
                val fields = listOf<View>(llm, notify, receive, key, url, bot, model, chat)
                fun enable(on: Boolean) {
                    fields.forEach { it.isEnabled = on }
                    for (i in 0 until save.childCount) save.getChildAt(i).isEnabled = on
                }
                enable(false)
                LabStore.worker.execute {
                    val saved = try {
                        synchronized(PlaybackCoach) {
                            check(PlaybackCoach.options === expected)
                            PlaybackCoach.save(CoachOptions())
                        }
                        true
                    } catch (_: Exception) { false }
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            enable(true)
                            val message = if (saved) {
                                llm.isChecked = false
                                notify.isChecked = false
                                receive.isChecked = false
                                listOf(key,url,bot,model,chat).forEach { it.text.clear() }
                                Ajustes924.text("Conexiones desactivadas y claves eliminadas",
                                    "Connections disabled and credentials removed")
                            } else Ajustes924.text(
                                "No se confirmó el borrado. Revisá el almacenamiento y volvé a intentarlo.",
                                "Deletion could not be confirmed. Check storage and try again.")
                            show(message)
                            Toast.makeText(this,message,Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        note("APE local    /    Control de reproducción",18f)
        val local = note(ApeLocal.summary())
        val localActions = row()
        button(localActions,"Ver diagnóstico local") {
            local.text = ApeLocal.summary()
            show(LabStore.notice)
        }
        note("APE funciona en el equipo. El asistente y Telegram conservan sus propios ajustes.")
    }
    @Deprecated("Document picker on API 21+")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code,result,data)
        if (MetadataBridge.onResult(this,code,result,data)) return
        val uri = data?.data ?: return
        if (code == 923 && result == RESULT_OK && uri.scheme=="content") {
            Flujo.flush()
            task {
                val rows = Flujo.export(checkNotNull(contentResolver.openOutputStream(uri,"wt")))
                "Traza guardada. Ventanas exportadas " + rows
            }
            return
        }
        if (code == 17 && result == RESULT_OK && uri.scheme=="content") task {
            LabStore.importProfile(checkNotNull(contentResolver.openInputStream(uri)))
            LabStore.notice
        }
    }
    companion object {
        fun open(context: Context) = context.startActivity(Intent(context,LabActivity::class.java))
    }
}
