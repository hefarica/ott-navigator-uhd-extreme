package com.hfrc.ottnavigator.uhdextreme.ingest

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCredentials
import com.hfrc.ottnavigator.uhdextreme.playback.LabStore
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One queue for background and focused guide lookups. No Player, Stream or
 * catalogue request is created by a scheduled job, even on a cold process. */
internal object GuideRefresh {
    private const val JOB = 7342
    val worker = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task,"uhd-guide").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var owner: IngestController? = null
    @Volatile private var db: GuideLedger? = null
    @Volatile private var safe = true
    @Volatile private var eventToken = -1
    private val bulk = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r,"uhd-xmltv") }
    fun cached(id: String, now: Long): GuidePage? = runCatching { db?.page(id,now) }.getOrNull()
    private val pulse = object : Runnable {
        override fun run() {
            safe = AppGraph.controller?.canRefreshGuide != false
            if (owner != null || running) main.postDelayed(this,500)
        }
    }
    private var running = false
    @Volatile private var generation = 0
    @Volatile var cooldownUntil = 0L
    var focus = emptyList<Int>()
    var priorityUntil = 0L
    private var pendingSave: java.util.concurrent.Future<*>? = null
    private fun scheduler() = AppGraph.context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
    private val refresh = Runnable { run(false) {} }

    fun attach(controller: IngestController, account: SavedIngest, zone: String) {
        if (owner === controller) return
        owner = controller
        main.removeCallbacks(pulse)
        pulse.run()
        val token = generation
        worker.execute {
            val store = AppGraph.ingestStore
            if (store.load() != account || token != generation) return@execute
            val t = SystemClock.elapsedRealtime()
            val saved = store.guide(account)
            if (token != generation) return@execute
            val pages = saved?.pages.orEmpty()
            if (token == generation && db == null) db = runCatching {
                store.guideKey(account)?.let { GuideLedger(AppGraph.context.cacheDir,it,zone) }
            }.getOrNull()
            if (saved == null || saved.zone != zone) store.writeGuide(account,GuideBatch(zone,saved?.completed ?: 0L,pages))
            Log.i("UHDEPG","restore=" + pages.size + " diskMs=" + (SystemClock.elapsedRealtime()-t))
            main.post {
                if (token == generation && owner === controller) {
                    controller.acceptPages(pages)
                    if (saved == null || saved.due(System.currentTimeMillis()/1000L)) main.postDelayed(refresh,4500)
                }
            }
            runCatching {
                val jobs = scheduler()
                if (jobs.allPendingJobs.none { it.id == JOB } && token == generation) {
                    val spec = JobInfo.Builder(JOB,ComponentName(AppGraph.context,GuideJobService::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(GuideBatch.INTERVAL*1000L).build()
                    Log.i("UHDEPG","periodSec=" + GuideBatch.INTERVAL + " scheduled=" +
                        (jobs.schedule(spec) == JobScheduler.RESULT_SUCCESS))
                }
            }.onFailure { Log.w("UHDEPG","schedule unavailable") }
        }
    }
    fun detach(cancel: Boolean) {
        generation++
        owner = null
        val old = db
        db = null
        if (old != null) bulk.execute { runCatching { old.close() } }
        main.removeCallbacks(pulse)
        focus = emptyList()
        priorityUntil = 0L
        cooldownUntil = 0L
        main.removeCallbacks(refresh)
        pendingSave?.cancel(false)
        if (cancel) runCatching { scheduler().cancel(JOB) }
    }

    fun saveSoon(pages: Map<Int,GuidePage>) {
        if (owner == null) return
        pendingSave?.cancel(false)
        val token = generation
        pendingSave = worker.schedule({
            val store = AppGraph.ingestStore
            val account = store.load() ?: return@schedule
            val batch = store.guide(account) ?: return@schedule
            if (token == generation) store.writeGuide(account,batch.copy(pages=batch.pages+pages))
        },4,TimeUnit.SECONDS)
    }

    fun run(periodic: Boolean, stopped: () -> Boolean = { false }, done: () -> Unit) {
        if (running || stopped()) { done(); return }
        val token = generation
        running = true
        val started = SystemClock.elapsedRealtime()
        fun valid() = token == generation && !stopped()
        fun end() {
            main.post {
                running = false
                if (!stopped()) done()
            }
        }
        val primary = focus
        val idsByStream = owner?.guideIds().orEmpty()
        main.removeCallbacks(pulse)
        pulse.run()
        worker.execute {
            try {
                val context = AppGraph.context
                val store = AppGraph.ingestStore
                val account = store.load() ?: return@execute end()
                val batch = store.guide(account) ?: return@execute end()
                val now = System.currentTimeMillis()/1000L
                if (!valid() || (!batch.due(now) && (!periodic || now-batch.completed < 6900L)) ||
                    now < cooldownUntil) return@execute end()
                val p = context.getSharedPreferences("crystal-tv",Context.MODE_PRIVATE)
                val history = p.getString("recent","").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
                val fav = p.getStringSet("fav",emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }
                val ids = GuideBatch.priority(history.take(1)+primary,fav,history,batch.pages.keys.toList().asReversed())
                val api = GuideFeed(XtreamCredentials(account.baseUrl,account.username,account.password),batch.zone)
                val ledger = db ?: runCatching {
                    store.guideKey(account)?.let { GuideLedger(context.cacheDir,it,batch.zone) }
                }.getOrNull()?.also { if (valid()) db = it }
                val pages = linkedMapOf<Int,GuidePage>()
                var hits = 0
                var errors = 0
                var streak = 0
                var io = 0L
                var transferred = 0L
                var pauses = 0
                fun finish() {
                    val elapsed = SystemClock.elapsedRealtime()-started
                    val count = pages.values.count { it.current(System.currentTimeMillis()/1000L) != null }
                    val complete = valid() && ids.isNotEmpty() && pages.size + hits == ids.size && streak < 3
                    if (valid()) {
                        val disk = store.guide(account) ?: batch
                        val merged = disk.pages.toMutableMap()
                        pages.forEach { (id,page) ->
                            if (page.rows.isNotEmpty()) { merged.remove(id); merged[id]=page }
                        }
                        store.writeGuide(account,GuideBatch(batch.zone,if (complete) now else disk.completed,merged))
                        val line = "EPG · " + (count + hits) + "/" + ids.size + " actuales · " + elapsed +
                            " ms · " + transferred/1024 + " KiB"
                        Log.i("UHDEPG","batchMs=$elapsed ioMs=$io bodyBytes=$transferred total=" + ids.size +
                            " hits=$hits queried=" + pages.size + " current=$count failures=$errors pauses=$pauses complete=$complete")
                        main.post {
                            if (valid()) {
                                LabStore.guide = line
                                owner?.acceptPages(pages)
                                if (!complete && owner != null && ids.isNotEmpty()) {
                                    main.removeCallbacks(refresh)
                                    main.postDelayed(refresh,300000)
                                }
                            }
                        }
                    }
                    end()
                }
                fun step(i: Int) {
                    if (!valid()) return end()
                    if (i == ids.size || streak >= 3 || SystemClock.elapsedRealtime()-started > 90000L ||
                        System.currentTimeMillis()/1000L < cooldownUntil || transferred >= 512*1024) return finish()
                    val id = ids[i]
                    val local = idsByStream[id]?.let { cached(it,now) }
                    if (local != null) {
                        pages[id] = local
                        return step(i+1)
                    }
                    val page = batch.pages[id]
                    if (page != null && page.current(now) != null && page.fresh(now,false)) {
                        hits++
                        return step(i+1)
                    }
                    main.post {
                        val defer = valid() && (SystemClock.elapsedRealtime() < priorityUntil ||
                            AppGraph.controller?.canRefreshGuide == false)
                        worker.schedule(next@{
                            if (!valid()) return@next end()
                            if (defer) { pauses++; return@next step(i) }
                            if (System.currentTimeMillis()/1000L < cooldownUntil) return@next finish()
                            val before = SystemClock.elapsedRealtime()
                            val result = runCatching { api.fetch(id,System.currentTimeMillis()/1000L,false) }
                                .getOrElse { GuidePage(emptyList(),GuideStatus.OFFLINE,now) }
                            io += SystemClock.elapsedRealtime()-before
                            transferred = api.bodyBytes
                            pages[id] = result
                            if (result.status == GuideStatus.OFFLINE || result.status == GuideStatus.DENIED ||
                                result.status == GuideStatus.INVALID) { errors++; streak++ } else streak = 0
                            if (result.status == GuideStatus.DENIED) cooldownUntil = System.currentTimeMillis()/1000L+300
                            step(i+1)
                        },if (defer) 1500L else 350L,TimeUnit.MILLISECONDS)
                    }
                }
                if (ledger == null) step(0)
                else bulk.execute {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    fun publish(idsChanged: Set<String>) {
                        if (!valid()) return
                        val current = ids.filter { idsByStream[it] in idsChanged }.mapNotNull { id ->
                            idsByStream[id]?.let { cached(it,System.currentTimeMillis()/1000L) }?.let { id to it }
                        }.toMap()
                        if (current.isNotEmpty()) main.post { if (valid()) owner?.acceptPages(current) }
                    }
                    val before = SystemClock.elapsedRealtime()
                    while (valid() && !safe && SystemClock.elapsedRealtime()-before < 20000) Thread.sleep(500)
                    if (valid() && safe) runCatching {
                        ledger.expire(now)
                        GuideBulk.fetch(store,account,ledger,{ valid() && safe },::publish) { endpoint ->
                            if (valid() && owner != null && eventToken != token) {
                                eventToken = token
                                Thread({
                                    val events = GuideFeed(XtreamCredentials(account.baseUrl,account.username,account.password),batch.zone)
                                    GuideEvents.listen(endpoint,events,{ generation == token && owner != null }) { ch,at,row ->
                                        if (generation == token) {
                                            val n = if (row == null) ledger.delete(ch,at) else ledger.apply(listOf(row))
                                            if (n > 0) main.post {
                                                if (generation == token) owner?.changedChannel(ch)
                                            }
                                        }
                                    }
                                },"uhd-guide-events").apply { isDaemon = true }.start()
                            }
                        }
                    }
                    worker.execute { step(0) }
                }
            } catch (_: Exception) { end() }
        }
    }
}

class GuideJobService : JobService() {
    private var pending: JobParameters? = null
    override fun onStartJob(params: JobParameters): Boolean {
        pending = params
        Handler(Looper.getMainLooper()).post {
            if (pending === params) GuideRefresh.run(true,{ pending !== params }) {
                if (pending === params) { pending = null; jobFinished(params,false) }
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        if (pending === params) pending = null
        return true
    }
}
