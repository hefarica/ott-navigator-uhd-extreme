package com.hfrc.ottnavigator.uhdextreme.ui

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.net.CookieHandler
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Only programme metadata can supply a photograph. Never infer team identity from a picture. */
@Composable
internal fun HomeArt(event: HomeEvent, modifier: Modifier, allowNetwork: Boolean, compact: Boolean = false) {
    val first = event.homeTeam?.trim().orEmpty()
    val second = event.awayTeam?.trim().orEmpty()
    val paired = first.isNotEmpty() && second.isNotEmpty()
    val photo = eventImage(event.artwork, if (compact) 352 else 1280, allowNetwork, if (compact) 520 else 280)
    BoxWithConstraints(modifier.clipToBounds()) {
        if (photo != null) {
            Image(photo, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.matchParentSize().eventBackdrop(event.theme))
        }
        val side = minOf(maxWidth * .15f, maxHeight * .32f, if (compact) 48.dp else 120.dp)
        if (paired) {
            val width = if (photo == null) side else side * .74f
            Row(Modifier.align(Alignment.CenterEnd).padding(end = maxWidth * .09f)
                .offset(y = -maxHeight * .06f), horizontalArrangement = Arrangement.spacedBy(width * .16f)) {
                TeamMark(first, event.homeBadge, width, allowNetwork)
                TeamMark(second, event.awayBadge, width, allowNetwork)
            }
        } else if (photo == null && event.artwork.isNullOrBlank()) {
            val logo = eventImage(event.sources.firstOrNull()?.streamIcon, 192, allowNetwork, 680)
            if (logo != null) Image(logo, null, Modifier.align(Alignment.CenterEnd)
                .padding(end = maxWidth * .14f).size(side), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun TeamMark(name: String, badge: String?, side: androidx.compose.ui.unit.Dp, allow: Boolean) {
    val image = eventImage(badge, 192, allow, 450)
    val letters = remember(name) {
        val words = name.split(' ', '-').filter { it.isNotBlank() }
        (if (words.size >= 2) words.take(2).joinToString("") { it.take(1) } else name.take(2))
            .uppercase(Locale.ROOT).take(2)
    }
    // Derived initials have a neutral, clearly distinct treatment from genuine club crests.
    val tone = if ((name.hashCode() and 1) == 0) Color(0xFF66F5DC) else Color(0xFFC7D6FF)
    Box(Modifier.size(side).background(Color(0xB30B1B33), CircleShape), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, name, Modifier.fillMaxSize(.79f), contentScale = ContentScale.Fit)
        else BasicText(letters, style = TextStyle(color = tone, fontFamily = Fira,
            fontWeight = FontWeight.SemiBold, fontSize = (side.value * .39f).sp), maxLines = 1)
    }
}

private fun Modifier.eventBackdrop(kind: HomeTheme) = drawWithCache {
    val ink = when (kind) {
        HomeTheme.FOOTBALL -> Color(0xFF139E90)
        HomeTheme.SPORTS -> Color(0xFF377BCD)
        HomeTheme.MOVIES, HomeTheme.SERIES -> Color(0xFF6755C0)
        HomeTheme.KIDS -> Color(0xFFCE6F4D)
        HomeTheme.MUSIC -> Color(0xFFAB488F)
        HomeTheme.CULTURE -> Color(0xFF3D857E)
        HomeTheme.NEWS -> Color(0xFF207BB5)
    }
    val w = size.width
    val h = size.height
    val center = Offset(w * .75f, h * .42f)
    val gradient = Brush.radialGradient(listOf(ink, Color(0xFF0B203D), Color(0xFF050C19)),
        center, maxOf(1f,w * .69f))
    val line = Color(0x35BCF7FA)
    val thin = Stroke(maxOf(1f, h * .004f))
    val court = Path().apply {
        moveTo(w * .56f,h * .12f); lineTo(w * .94f,h * .12f)
        lineTo(w * 1.21f,h * .98f); lineTo(w * .29f,h * .98f); close()
        moveTo(w * .46f,center.y); lineTo(w * 1.04f,center.y)
    }
    onDrawBehind {
        drawRect(gradient)
        when (kind) {
            HomeTheme.FOOTBALL, HomeTheme.SPORTS -> {
                drawPath(court, line, style = thin)
                drawOval(line, Offset(center.x - w*.077f,center.y - h*.073f),
                    Size(w*.154f,h*.146f), style = thin)
            }
            HomeTheme.MUSIC -> repeat(27) { i ->
                val dx = (i - 13) * w * .018f
                val dy = h * (.06f + (i * 17 % 13) * .016f)
                drawLine(line, center + Offset(dx,-dy), center + Offset(dx,dy), w*.006f)
            }
            else -> repeat(5) { i -> drawCircle(line, h * (.13f + .11f * i), center, style = thin) }
        }
    }
}

@Composable
private fun eventImage(address: String?, edge: Int, allow: Boolean, waitMs: Long): ImageBitmap? {
    val uri = remember(address) { homeArtworkUri(address) } ?: return null
    // Reset the result synchronously on a change of event, even if the previous read is finishing.
    var result by remember(uri,edge) { mutableStateOf(ArtPool.get(uri,edge)) }
    LaunchedEffect(uri,edge,allow) {
        if (result == null && allow) {
            delay(waitMs)
            result = withContext(Dispatchers.IO) {
                ArtPool.slot.withPermit { ArtPool.load(uri,edge) { isActive } }
            }
        }
    }
    return result
}

private val mediaPath = Regex(
    """(?:^|/)(?:live|stream|timeshift|movie|series|player_api\.php|get\.php)(?:/|$)|\.(?:m3u8?|mpd|ts|m2ts|mp4|m4s|mkv|avi|webm|mov|aac|mp3|flv)(?:$|/)""",
    RegexOption.IGNORE_CASE,
)

internal fun homeArtworkUri(address: String?): URI? {
    val text = address?.trim()?.takeIf { it.length in 9..2048 } ?: return null
    val uri = try { URI(text) } catch (_: Exception) { return null }
    if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("https","http") || uri.host.isNullOrBlank() ||
        uri.userInfo != null || uri.fragment != null || uri.port !in -1..65535 || uri.port == 0 ||
        uri.path.isNullOrBlank() || mediaPath.containsMatchIn(uri.path)) return null
    return uri
}

private object ArtPool {
    val slot = Semaphore(1)
    private const val LIMIT = 786_432
    private val images = object : LruCache<String, ImageBitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    // Keep encoded bytes briefly so a card and its large view share one transfer.
    private val bytes = object : LruCache<URI, ByteArray>(1536 * 1024) {
        override fun sizeOf(key: URI, value: ByteArray) = value.size
    }
    private val failed = LruCache<URI, Long>(64)
    fun get(uri: URI, edge: Int): ImageBitmap? = images.get("$edge:$uri")

    fun load(uri: URI, edge: Int, alive: () -> Boolean): ImageBitmap? {
        get(uri,edge)?.let { return it }
        if (!alive() || (failed.get(uri) ?: 0L) > SystemClock.elapsedRealtime()) return null
        val image = try {
            val data = bytes.get(uri) ?: download(uri,alive)
            if (data != null && alive()) decode(data,edge)?.also {
                bytes.put(uri,data)
                images.put("$edge:$uri",it)
            } else null
        } catch (_: Exception) { null }
        if (image == null && alive()) failed.put(uri, SystemClock.elapsedRealtime() + 60_000)
        return image
    }

    private fun download(uri: URI, alive: () -> Boolean): ByteArray? {
        if (CookieHandler.getDefault() != null || InetAddress.getAllByName(uri.host).any {
                it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                    it.isSiteLocalAddress || it.isMulticastAddress
            } || !alive()) return null
        val http = uri.toURL().openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 1200
            http.readTimeout = 1400
            http.setRequestProperty("Accept","image/webp,image/jpeg,image/png")
            val deadline = SystemClock.elapsedRealtime() + 3200
            if (http.responseCode != 200 || !alive() || http.contentLength > LIMIT ||
                http.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) !in
                    setOf("image/jpeg","image/png","image/webp")) return null
            val result = ByteArrayOutputStream(16384)
            http.inputStream.use { stream ->
                val buf = ByteArray(8192)
                while (alive() && SystemClock.elapsedRealtime() < deadline) {
                    val n = stream.read(buf)
                    if (n < 0) return result.toByteArray()
                    if (n == 0 || result.size() + n > LIMIT) return null
                    result.write(buf, 0, n)
                }
            }
            return null
        } finally { http.disconnect() }
    }

    private fun decode(bytes: ByteArray, edge: Int): ImageBitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        if (opts.outWidth !in 1..8192 || opts.outHeight !in 1..8192 ||
            opts.outWidth.toLong() * opts.outHeight > 20_000_000) return null
        while (maxOf(opts.outWidth,opts.outHeight) > edge * opts.inSampleSize.coerceAtLeast(1)) {
            opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
        }
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.asImageBitmap()
    }
}
