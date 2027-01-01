package com.civicos.feature.map

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.model.HeadingTracker
import com.civicos.core.model.MapCamera
import com.civicos.core.model.RoadKind
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlinx.coroutines.delay

/** Dónde está la cámara en este cuadro. Se cambia sin recomponer: sólo repinta el Canvas. */
private class CameraState {
    var lat = 0.0
    var lon = 0.0
    var heading = 0.0
    var pxPerMeter = 0f
    var ready = false
}

/** Nombre pegado a un punto de su calle. */
private class RoadLabel(val x: Float, val y: Float, val text: TextLayoutResult)

/** Segmentos [x1, y1, x2, y2...] que se pintan juntos; crece y se reutiliza entre cuadros. */
private class LineBatch {
    var points = FloatArray(2048)
    var size = 0
    fun add(x1: Float, y1: Float, x2: Float, y2: Float) {
        if (size + 4 > points.size) points = points.copyOf(points.size * 2)
        points[size++] = x1
        points[size++] = y1
        points[size++] = x2
        points[size++] = y2
    }
}

/**
 * Mapa en perspectiva que gira con el auto: la flecha siempre ve al frente. Dibuja las calles
 * como líneas (sin imágenes), con la calle donde vas iluminada. Sólo repinta mientras algo se mueve.
 */
@Composable
fun NavMap(
    fix: MapFix?,
    scene: RoadScene?,
    streetName: String?,
    modifier: Modifier = Modifier,
    labelSize: TextUnit = 19.sp,
    /** Descanso entre cuadros: en chico se nota menos y deja aire al tablero. */
    frameDelayMs: Long = 28L,
    /** Parte de arriba, de 0 a 1, donde no van nombres de calles. */
    labelsFrom: Float = 0.12f,
) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val cam = remember { CameraState() }
    var frame by remember { mutableIntStateOf(0) }
    val scaleTarget = metersToPixels(fix?.speedMs)

    LaunchedEffect(fix, animate) {
        if (fix == null) return@LaunchedEffect
        // El GPS avisa cada segundo: se apunta a donde irás un segundo después para no ir atrasados.
        val step = if (fix.moving && fix.bearingDeg != null) (fix.speedMs ?: 0.0).coerceAtMost(60.0) else 0.0
        val course = Math.toRadians(fix.bearingDeg ?: 0.0)
        val toLat = fix.lat + step * cos(course) / RoadScene.METERS_PER_DEGREE
        val toLon = fix.lon + step * kotlin.math.sin(course) / (RoadScene.METERS_PER_DEGREE * cos(Math.toRadians(fix.lat)))
        val toHeading = fix.bearingDeg ?: cam.heading
        val far = kotlin.math.abs(toLat - cam.lat) > 0.004 || kotlin.math.abs(toLon - cam.lon) > 0.004
        if (!animate || !cam.ready || far) {
            cam.lat = if (animate) fix.lat else toLat
            cam.lon = if (animate) fix.lon else toLon
            cam.heading = toHeading
            cam.pxPerMeter = scaleTarget
            cam.ready = true
            frame++
            if (!animate) return@LaunchedEffect
        }
        val fromLat = cam.lat
        val fromLon = cam.lon
        val start = withFrameMillis { it }
        var last = start
        while (true) {
            delay(frameDelayMs)
            val now = withFrameMillis { it }
            val ease = 1.0 - exp(-(now - last) / 350.0)
            last = now
            val t = ((now - start) / 1000.0).coerceAtMost(1.0)
            cam.lat = fromLat + (toLat - fromLat) * t
            cam.lon = fromLon + (toLon - fromLon) * t
            val turn = HeadingTracker.turn(cam.heading, toHeading)
            cam.heading += turn * ease
            cam.pxPerMeter += ((scaleTarget - cam.pxPerMeter) * ease).toFloat()
            frame++
            if (t >= 1.0 && kotlin.math.abs(turn) < 0.3 && kotlin.math.abs(scaleTarget - cam.pxPerMeter) < 0.01f) break
        }
    }

    val measurer = rememberTextMeasurer(cacheSize = 48)
    val labelStyle = TextStyle(fontSize = labelSize, fontWeight = FontWeight.Medium)
    var labels by remember { mutableStateOf<List<RoadLabel>>(emptyList()) }
    LaunchedEffect(fix, scene, streetName) {
        labels = if (fix == null || scene == null) emptyList() else pickLabels(fix, scene, streetName).map { (road, x, y) ->
            RoadLabel(x, y, measurer.measure(road.name.orEmpty(), labelStyle, maxLines = 1))
        }
    }

    // Punta cuadrada: tapa las uniones y la GPU la dibuja mucho más rápido que la redonda.
    val batches = remember { Array(RoadKind.entries.size * 2 + 2) { LineBatch() } }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.SQUARE; style = Paint.Style.STROKE } }
    // Suelo más profundo que las tarjetas para que las calles parezcan encendidas.
    val ground = if (colors.isDark) colors.surface else colors.cardElevated
    val minor = if (colors.isDark) blend(ground, colors.outline, 0.75f) else Color.White
    val medium = if (colors.isDark) blend(colors.outline, colors.primary, 0.4f) else blend(Color.White, colors.primary, 0.28f)
    val major = blend(ground, colors.primary, if (colors.isDark) 0.68f else 0.5f)

    Canvas(modifier) {
        frame // Suscribe el dibujo al movimiento de la cámara.
        drawRect(ground)
        val carX = size.width / 2
        val carY = size.height * 0.76f
        val horizon = size.height * 0.06f
        if (cam.ready && scene != null) {
            val camera = MapCamera(scene.east(cam.lon), scene.north(cam.lat), cam.heading, cam.pxPerMeter.dp.toPx(), carX, carY, horizon)
            drawGround(camera, scene, cam, colors.outline.copy(alpha = if (colors.isDark) 0.22f else 0.35f))
            batches.forEach { it.size = 0 }
            collect(camera, scene, cam, streetName, batches)
            val unit = 1.dp.toPx()
            val zoom = (cam.pxPerMeter / 3f).toDouble().pow(0.35).toFloat().coerceIn(0.6f, 1.2f)
            val canvas = drawContext.canvas.nativeCanvas
            fun stroke(batch: LineBatch, color: Color, widthDp: Float) {
                if (batch.size == 0) return
                paint.color = color.toArgb()
                paint.strokeWidth = widthDp * unit * zoom
                canvas.drawLines(batch.points, 0, batch.size, paint)
            }
            // De la menos a la más importante; lo lejano va más delgado.
            for (kind in RoadKind.entries.reversed()) {
                val (color, width) = when (kind) {
                    RoadKind.MINOR -> minor to 9f
                    RoadKind.MEDIUM -> medium to 13f
                    RoadKind.MAJOR -> major to 17f
                }
                stroke(batches[kind.ordinal * 2 + 1], color, width * 0.42f)
                stroke(batches[kind.ordinal * 2], color, width)
            }
            val near = batches[batches.size - 2]
            val distant = batches[batches.size - 1]
            for ((extra, alpha) in GLOW) {
                stroke(distant, colors.primary.copy(alpha = alpha), 7f + extra * 0.5f)
                stroke(near, colors.primary.copy(alpha = alpha), 16f + extra)
            }
            stroke(distant, colors.primary, 7f)
            stroke(near, colors.primary, 16f)
            // El mapa se pierde en la distancia.
            drawRect(
                Brush.verticalGradient(0f to ground, 0.16f to ground.copy(alpha = 0.85f), 0.42f to ground.copy(alpha = 0f), endY = size.height),
            )
            drawLabels(camera, scene, labels, if (colors.isDark) Color(0xFF05080D) else Color(0xFF0C1D30), labelsFrom)
        }
        if (cam.ready) {
            drawCar(Offset(carX, carY), colors.primary, known = fix?.bearingDeg != null)
            drawNorth(cam.heading.toFloat(), colors.secondaryText, colors.danger)
        }
    }
}

private val GLOW = listOf(26f to 0.10f, 14f to 0.16f, 6f to 0.25f)

/** Pixeles (dp) por metro: de cerca en ciudad y de lejos en carretera. */
private fun metersToPixels(speedMs: Double?): Float {
    val kmh = (speedMs ?: 0.0) * 3.6
    // Cambia de forma continua para que el acercamiento no brinque entre velocidades.
    return (3.4 / (1.0 + (kmh / 55.0).pow(1.6))).toFloat().coerceAtLeast(0.7f)
}

private fun blend(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

/** Junta los segmentos visibles por importancia y distancia. Los dos últimos lotes son la calle actual. */
private fun DrawScope.collect(camera: MapCamera, scene: RoadScene, cam: CameraState, streetName: String?, batches: Array<LineBatch>) {
    val x0 = scene.east(cam.lon).toFloat()
    val y0 = scene.north(cam.lat).toFloat()
    val farthest = (camera.depthM * 6f).coerceAtMost(3_000f)
    val nearest = -camera.depthM * 0.38f
    val split = camera.depthM * 0.9f
    for (road in scene.roads) {
        if (road.left > x0 + farthest || road.right < x0 - farthest || road.bottom > y0 + farthest || road.top < y0 - farthest) continue
        // Los callejones lejanos sólo ensucian el horizonte.
        val limit = if (road.kind == RoadKind.MINOR) farthest * 0.5f else farthest
        val current = streetName != null && road.name == streetName
        val base = if (current) batches.size - 2 else road.kind.ordinal * 2
        var r1 = camera.right(road.xs[0], road.ys[0])
        var a1 = camera.ahead(road.xs[0], road.ys[0])
        for (i in 1 until road.xs.size) {
            val r2 = camera.right(road.xs[i], road.ys[i])
            val a2 = camera.ahead(road.xs[i], road.ys[i])
            if (maxOf(a1, a2) > nearest && minOf(a1, a2) < limit) {
                // Se corta lo que queda detrás de la cámara o más allá del horizonte.
                val t1 = cut(a1, a2, nearest, limit)
                val t2 = cut(a2, a1, nearest, limit)
                val na1 = a1 + (a2 - a1) * t1
                val na2 = a2 + (a1 - a2) * t2
                val sx1 = camera.screenX(r1 + (r2 - r1) * t1, na1)
                val sx2 = camera.screenX(r2 + (r1 - r2) * t2, na2)
                if (maxOf(sx1, sx2) > -40f && minOf(sx1, sx2) < size.width + 40f) {
                    val batch = batches[if ((na1 + na2) / 2 < split) base else base + 1]
                    batch.add(sx1, camera.screenY(na1), sx2, camera.screenY(na2))
                }
            }
            r1 = r2
            a1 = a2
        }
    }
}

/** Cuánto recorrer de [from] hacia [to] para entrar al rango visible. */
private fun cut(from: Float, to: Float, low: Float, high: Float): Float = when {
    from < low -> (low - from) / (to - from)
    from > high -> (high - from) / (to - from)
    else -> 0f
}

/** Cuadrícula fija al terreno: hace visible el movimiento aunque no haya calles cerca. */
private fun DrawScope.drawGround(camera: MapCamera, scene: RoadScene, cam: CameraState, color: Color) {
    val step = if (cam.pxPerMeter > 1.6f) 50f else 200f
    val reach = (camera.depthM * 3f).coerceAtMost(step * 14)
    val nearest = -camera.depthM * 0.38f
    val cx = floor(scene.east(cam.lon) / step).toFloat() * step
    val cy = floor(scene.north(cam.lat) / step).toFloat() * step
    val n = (reach / step).toInt()
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        val a1 = camera.ahead(x1, y1)
        val a2 = camera.ahead(x2, y2)
        if (maxOf(a1, a2) <= nearest) return
        val r1 = camera.right(x1, y1)
        val r2 = camera.right(x2, y2)
        val t1 = cut(a1, a2, nearest, Float.MAX_VALUE)
        val t2 = cut(a2, a1, nearest, Float.MAX_VALUE)
        val na1 = a1 + (a2 - a1) * t1
        val na2 = a2 + (a1 - a2) * t2
        drawLine(
            color, Offset(camera.screenX(r1 + (r2 - r1) * t1, na1), camera.screenY(na1)),
            Offset(camera.screenX(r2 + (r1 - r2) * t2, na2), camera.screenY(na2)), strokeWidth = 1.dp.toPx(),
        )
    }
    for (i in -n..n) {
        line(cx + i * step, cy - reach, cx + i * step, cy + reach)
        line(cx - reach, cy + i * step, cx + reach, cy + i * step)
    }
}

/** Las calles con nombre más cercanas al frente, una vez cada una. */
private fun pickLabels(fix: MapFix, scene: RoadScene, streetName: String?): List<Triple<RoadLine, Float, Float>> {
    val camera = MapCamera(scene.east(fix.lon), scene.north(fix.lat), fix.bearingDeg ?: 0.0, metersToPixels(fix.speedMs), 0f, 400f, 30f)
    val from = camera.depthM * 0.18f
    val to = camera.depthM * 2.2f
    val x0 = scene.east(fix.lon).toFloat()
    val y0 = scene.north(fix.lat).toFloat()
    class Best(val road: RoadLine, val x: Float, val y: Float, val score: Float)
    val best = HashMap<String, Best>()
    for (road in scene.roads) {
        val name = road.name ?: continue
        if (name == streetName) continue
        if (road.left > x0 + to || road.right < x0 - to || road.bottom > y0 + to || road.top < y0 - to) continue
        for (i in 0 until road.xs.size - 1) {
            val x = (road.xs[i] + road.xs[i + 1]) / 2
            val y = (road.ys[i] + road.ys[i + 1]) / 2
            val ahead = camera.ahead(x, y)
            val right = kotlin.math.abs(camera.right(x, y))
            if (ahead !in from..to || right > camera.depthM * 1.1f + ahead * 0.6f) continue
            // Mejor a un lado que encima de tu calle, y primero las avenidas.
            val score = ahead + right * 0.6f + (if (right < camera.depthM * 0.25f) 80f else 0f) + road.kind.ordinal * camera.depthM * 0.35f
            if (score < (best[name]?.score ?: Float.MAX_VALUE)) best[name] = Best(road, x, y, score)
        }
    }
    return best.values.sortedBy { it.score }.take(12).map { Triple(it.road, it.x, it.y) }
}

/** Nombres siempre derechos, sin encimarse entre sí ni tapar el auto. */
private fun DrawScope.drawLabels(camera: MapCamera, scene: RoadScene, labels: List<RoadLabel>, plate: Color, from: Float) {
    val px = 9.dp.toPx()
    val py = 4.dp.toPx()
    val taken = ArrayList<Rect>(8)
    taken += Rect(Offset(size.width / 2, size.height * 0.76f), 62.dp.toPx())
    for (label in labels) {
        if (taken.size > 7) break
        val ahead = camera.ahead(label.x, label.y)
        if (ahead < 0f) continue
        val cx = camera.screenX(camera.right(label.x, label.y), ahead)
        val cy = camera.screenY(ahead)
        val w = label.text.size.width + px * 2
        val h = label.text.size.height + py * 2
        val box = Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        if (box.left < 8f || box.right > size.width - 8f || box.top < size.height * from || box.bottom > size.height * 0.94f) continue
        if (taken.any { it.overlaps(box.inflate(px)) }) continue
        taken += box
        drawRoundRect(plate.copy(alpha = 0.82f), box.topLeft, box.size, CornerRadius(6.dp.toPx()))
        drawText(label.text, Color.White, Offset(box.left + px, box.top + py))
    }
}

/** El auto: siempre viendo hacia arriba, con su haz de luz al frente. */
private fun DrawScope.drawCar(at: Offset, color: Color, known: Boolean) {
    val u = 1.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), at, 74 * u), 74 * u, at)
    if (!known) {
        // Sin rumbo todavía no se sabe hacia dónde ve el auto.
        drawCircle(Color.White, 17 * u, at)
        drawCircle(Color(0xFF0B63CE), 12 * u, at)
        return
    }
    val beam = Path().apply {
        moveTo(at.x - 10 * u, at.y - 14 * u)
        lineTo(at.x - 74 * u, at.y - 190 * u)
        lineTo(at.x + 74 * u, at.y - 190 * u)
        lineTo(at.x + 10 * u, at.y - 14 * u)
        close()
    }
    drawPath(beam, Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.30f)), at.y - 190 * u, at.y - 14 * u))
    fun half(side: Float) = Path().apply {
        moveTo(at.x, at.y - 40 * u)
        lineTo(at.x + side * 31 * u, at.y + 30 * u)
        lineTo(at.x, at.y + 15 * u)
        close()
    }
    // Dos caras, como si la flecha tuviera volumen.
    val outline = Stroke(7 * u, join = StrokeJoin.Round)
    listOf(-1f, 1f).forEach { drawPath(half(it), Color(0xFF05080D), style = outline) }
    drawPath(half(-1f), Color.White)
    drawPath(half(1f), Color(0xFFB9CDE2))
}

/** Aguja pequeña que señala el norte, porque el mapa gira. */
private fun DrawScope.drawNorth(heading: Float, color: Color, north: Color) {
    val u = 1.dp.toPx()
    val c = Offset(size.width - 40 * u, 40 * u)
    rotate(-heading, c) {
        fun needle(sign: Float) = Path().apply {
            moveTo(c.x, c.y - sign * 22 * u)
            lineTo(c.x + 8 * u, c.y)
            lineTo(c.x - 8 * u, c.y)
            close()
        }
        drawPath(needle(1f), north)
        drawPath(needle(-1f), color)
    }
}
