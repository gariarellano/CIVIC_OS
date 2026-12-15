package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.SystemClock
import com.civicos.R
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.IntroState
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.neonFrame
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.designsystem.rememberCountUp
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.MaintenanceStatus
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.VehicleWarning
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.maintenance.MaintenanceViewModel
import com.civicos.feature.maintenance.formatKm
import com.civicos.feature.shell.VehicleTab
import com.civicos.feature.shell.VehicleUiState
import com.civicos.launcher.LauncherViewModel
import com.civicos.media.NowPlaying
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pantalla de inicio estilo HUD rojo: reloj y mapa a la izquierda, velocímetro
 * con la foto del auto al centro, y música + datos OBD a la derecha.
 */
@Composable
fun HomeScreen(
    state: VehicleUiState,
    launcher: LauncherViewModel,
    onOpenVehicleTab: (VehicleTab) -> Unit,
    onOpenNavigation: () -> Unit,
    maintenance: MaintenanceViewModel = hiltViewModel(),
) {
    val nowPlaying by launcher.nowPlaying.collectAsStateWithLifecycle()
    val hasMediaPermission by launcher.hasMediaPermission.collectAsStateWithLifecycle()
    val odometer by maintenance.odometer.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ClockCard(state, Modifier.fillMaxWidth().height(214.dp))
            MapCard(onClick = onOpenNavigation, modifier = Modifier.fillMaxWidth().weight(1f))
        }
        // Se reconstruye al despertar el estéreo para repetir la presentación.
        key(IntroState.wakeEpoch) {
            HudCluster(
                state = state,
                odometerKm = odometer.km,
                onOpenVehicleTab = onOpenVehicleTab,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Column(Modifier.width(292.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HudMediaCard(
                nowPlaying = nowPlaying,
                hasPermission = hasMediaPermission,
                onRequestPermission = launcher::openMediaPermission,
                onPlayPause = launcher::playPause,
                onNext = launcher::next,
                onPrevious = launcher::previous,
                onOpenSource = launcher::openMediaSource,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            ObdCard(state, onClick = { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) }, modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Hora, fecha y temperatura exterior (sólo si el auto la reporta por OBD). */
@Composable
private fun ClockCard(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    CivicCard(modifier, padding = 14.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(TimeFormat.time(state.nowMs), color = colors.text, fontSize = 62.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(longDate(state.nowMs), color = colors.text, fontSize = 20.sp, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(2.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, colors.primary, Color.Transparent))),
        )
        Spacer(Modifier.weight(1f))
        val outside = state.snapshot.outsideTempC
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Thermostat, null, tint = colors.primary, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                UnitFormatter.temperature(outside, state.preferences.units.temperature),
                color = if (outside == null) colors.secondaryText else colors.text,
                fontSize = 40.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
        Text("Temperatura exterior", color = colors.secondaryText, fontSize = 15.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.weight(1f))
    }
}

private val DAYS = listOf("Dom.", "Lun.", "Mar.", "Mié.", "Jue.", "Vie.", "Sáb.")
private val MONTHS = listOf("Ene.", "Feb.", "Mar.", "Abr.", "May.", "Jun.", "Jul.", "Ago.", "Sep.", "Oct.", "Nov.", "Dic.")

/** "Mar. 15 Dic. 2026". */
private fun longDate(ms: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    return "${DAYS[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]} ${c.get(java.util.Calendar.DAY_OF_MONTH)} " +
        "${MONTHS[c.get(java.util.Calendar.MONTH)]} ${c.get(java.util.Calendar.YEAR)}"
}

/** Velocímetro central con la foto del auto, barras de temperatura y gasolina, ODO, cambio y viaje. */
@Composable
private fun HudCluster(
    state: VehicleUiState,
    odometerKm: Double?,
    onOpenVehicleTab: (VehicleTab) -> Unit,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    val animate = LocalAnimationsEnabled.current
    // La presentación (auto entrando) se hace una vez por arranque.
    val firstShow = remember { val first = !IntroState.played; IntroState.played = true; first }

    Box(modifier.clusterFrame(colors.primary)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                CoolantBar(state, Modifier.width(92.dp).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) })
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val speedMax = if (units.speed == SpeedUnit.KMH) 220f else 140f
                    Speedometer(
                        value = s.speedKmh?.let { UnitFormatter.convertSpeed(it, units.speed).toFloat() },
                        maxValue = speedMax,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Velocidad digital.
                    Column(
                        Modifier.align(Alignment.TopCenter).padding(top = 112.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val speed = s.speedKmh
                        Text(
                            speed?.let { UnitFormatter.convertSpeed(it, units.speed).roundToInt().toString() } ?: UnitFormatter.NOT_AVAILABLE,
                            color = if (speed == null) colors.secondaryText else colors.text,
                            fontSize = if (speed == null) 48.sp else 84.sp,
                            fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1,
                        )
                        Text(units.speed.symbol, color = colors.text, fontSize = 20.sp)
                    }
                    AnimatedCar(
                        // Con datos obsoletos el motor cuenta como apagado: así, al reconectar
                        // con el motor en marcha, se detecta el arranque y se encienden las luces.
                        engineRunning = s.engineRunning == true && !state.isStale,
                        slideIn = firstShow && animate,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.84f),
                    )
                    val warning = state.warnings.firstOrNull()
                    if (warning != null) {
                        val critical = warning == VehicleWarning.OVERHEATING || warning == VehicleWarning.LOW_BATTERY
                        val tint = if (critical) colors.danger else colors.warning
                        val blink = rememberBlink(critical)
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = 4.dp).graphicsLayer { alpha = blink }.clip(RoundedCornerShape(50))
                                .background(Color(0xE6140A0D)).border(1.dp, tint, RoundedCornerShape(50))
                                .padding(horizontal = 14.dp, vertical = 5.dp),
                        ) {
                            Text("⚠ ${warning.label}" + if (s.source.isSimulated) " (simulado)" else "", color = tint, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    } else {
                        state.nextService?.let { next ->
                            ServicePill(next, onClick = { onOpenVehicleTab(VehicleTab.MAINTENANCE) }, modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
                        }
                    }
                }
                FuelBar(state, Modifier.width(100.dp).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.TRIPS) })
            }
            BottomInfoRow(state, odometerKm, onOpenVehicleTab, Modifier.fillMaxWidth().height(50.dp))
        }
    }
}

/**
 * Marco de neón del tablero central: bordes superiores biselados y laterales
 * inclinados, con resplandor por trazos (sin blur).
 */
private fun Modifier.clusterFrame(red: Color): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val cut = 34.dp.toPx()
    val path = Path().apply {
        moveTo(cut * 2.2f, 0f)
        lineTo(w - cut * 2.2f, 0f)
        lineTo(w, cut * 2.4f)
        lineTo(w, h - cut * 0.6f)
        lineTo(w - cut * 0.6f, h)
        lineTo(cut * 0.6f, h)
        lineTo(0f, h - cut * 0.6f)
        lineTo(0f, cut * 2.4f)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(Color(0x66000000), Color(0x33140608), Color(0x99000000))))
    for (i in 3 downTo 1) drawPath(path, red.copy(alpha = 0.07f), style = Stroke(width = i * 6.dp.toPx()))
    drawPath(path, Brush.verticalGradient(listOf(red, red.copy(alpha = 0.35f), red)), style = Stroke(width = 2.dp.toPx()))
}

/**
 * Velocímetro tipo HUD: aro cromado, banda roja ancha de 240°, marcas cada 5
 * y números grandes cada 20, aguja roja y resplandor interior. Lo fijo se
 * guarda en caché; la banda encendida y la aguja se redibujan con la velocidad.
 */
@Composable
private fun Speedometer(value: Float?, maxValue: Float, modifier: Modifier) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val target = ((value ?: 0f) / maxValue).coerceIn(0f, 1f)
    val progress by animateFloatAsState(target, if (animate) tween(350) else snap(), label = "speed")
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
    val start = 150f
    val sweep = 230f
    Box(
        modifier.drawWithCache {
            val radius = minOf(size.width / 2f, size.height * 0.62f) - 12.dp.toPx()
            val center = Offset(size.width / 2f, radius + 14.dp.toPx())
            fun at(r: Float, deg: Float): Offset {
                val a = Math.toRadians(deg.toDouble())
                return Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat())
            }
            fun box(r: Float) = Pair(Offset(center.x - r, center.y - r), Size(r * 2, r * 2))
            val band = 16.dp.toPx()
            val (bandTl, bandSize) = box(radius)
            val (chromeTl, chromeSize) = box(radius + band / 2 + 7.dp.toPx())
            val (rimTl, rimSize) = box(radius + band / 2 + 2.dp.toPx())
            // Números cada 20 (sin el 0, que queda detrás del auto como en el diseño).
            val labels = (20..maxValue.toInt() step 20).map { v ->
                val layout = measurer.measure(v.toString(), labelStyle)
                val p = at(radius - band / 2 - 34.dp.toPx(), start + sweep * v / maxValue)
                layout to Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f)
            }
            val ticks = (0..(maxValue / 5).toInt()).map { i ->
                val deg = start + sweep * i * 5 / maxValue
                val major = i % 4 == 0
                val outer = radius - band / 2 - 2.dp.toPx()
                val inner = outer - (if (major) 16.dp else if (i % 2 == 0) 9.dp else 6.dp).toPx()
                Triple(at(outer, deg), at(inner, deg), major)
            }
            val bandBrush = Brush.sweepGradient(
                listOf(Color(0xFF7A0710), colors.primary, Color(0xFFFF5A62), colors.primary, Color(0xFF7A0710)),
                center = center,
            )
            onDrawBehind {
                // Resplandor rojo interior.
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors.primary.copy(alpha = 0.26f), colors.primary.copy(alpha = 0.08f), Color.Transparent),
                        center = center, radius = radius,
                    ),
                    radius = radius, center = center,
                )
                // Aro cromado y filo rojo.
                drawArc(
                    Brush.sweepGradient(listOf(Color(0xFF5A5D63), Color(0xFFE9ECF0), Color(0xFF6B6E74), Color(0xFFE9ECF0), Color(0xFF5A5D63)), center = center),
                    start - 3f, sweep + 6f, false, chromeTl, chromeSize, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(colors.primary.copy(alpha = 0.55f), start - 2f, sweep + 4f, false, rimTl, rimSize, style = Stroke(1.5.dp.toPx()))
                // Banda apagada.
                drawArc(Color(0xFF3A0A10), start, sweep, false, bandTl, bandSize, style = Stroke(band))
                // Banda encendida hasta la velocidad actual, con resplandor.
                if (progress > 0.002f) {
                    for (i in 3 downTo 1) {
                        drawArc(colors.primary.copy(alpha = 0.10f), start, sweep * progress, false, bandTl, bandSize, style = Stroke(band + i * 8.dp.toPx()))
                    }
                    drawArc(bandBrush, start, sweep * progress, false, bandTl, bandSize, style = Stroke(band))
                }
                ticks.forEach { (a, b, major) ->
                    drawLine(
                        if (major) Color.White else Color.White.copy(alpha = 0.55f), a, b,
                        strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(),
                    )
                }
                labels.forEach { (layout, pos) -> drawText(layout, topLeft = pos) }
                // Aguja.
                val deg = start + sweep * progress
                val tip = at(radius + band / 2, deg)
                val base = at(radius * 0.58f, deg)
                drawLine(colors.primary.copy(alpha = 0.25f), base, tip, strokeWidth = 12.dp.toPx(), cap = StrokeCap.Round)
                drawLine(colors.primary, base, tip, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFFFFB0B4), at(radius * 0.75f, deg), tip, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
        },
    )
}

/**
 * Barra vertical por segmentos (de abajo hacia arriba) con corchete de neón
 * por fuera. [fraction] null deja todos los segmentos apagados (N/D).
 */
@Composable
private fun SegmentBar(fraction: Float?, modifier: Modifier, bracketLeft: Boolean, segments: Int = 12, colorAt: (Float) -> Color) {
    val dim = Color(0xFF2A1418)
    val red = CivicTheme.colors.primary
    Canvas(modifier) {
        val inset = 10.dp.toPx()
        // Corchete curvo.
        val bx = if (bracketLeft) 0f else size.width
        val inward = if (bracketLeft) inset else -inset
        val bracket = Path().apply {
            moveTo(bx + inward, 0f)
            quadraticBezierTo(bx, 0f, bx, inset)
            lineTo(bx, size.height - inset)
            quadraticBezierTo(bx, size.height, bx + inward, size.height)
        }
        drawPath(bracket, red.copy(alpha = 0.25f), style = Stroke(6.dp.toPx()))
        drawPath(bracket, Color(0xFFE6E8EC), style = Stroke(2.dp.toPx()))

        val left = if (bracketLeft) inset + 4.dp.toPx() else 0f
        val right = if (bracketLeft) size.width else size.width - inset - 4.dp.toPx()
        val w = right - left
        val gap = 4.dp.toPx()
        val h = (size.height - 8.dp.toPx() - gap * (segments - 1)) / segments
        val lit = fraction?.let { (it.coerceIn(0f, 1f) * segments).roundToInt() } ?: 0
        for (i in 0 until segments) {
            val y = size.height - 4.dp.toPx() - (i + 1) * h - i * gap
            val on = i < lit
            val c = colorAt((i + 0.5f) / segments)
            if (on) {
                drawRoundRect(c.copy(alpha = 0.3f), Offset(left - 2f, y - 2f), Size(w + 4f, h + 4f), CornerRadius(4f, 4f))
                drawRoundRect(
                    Brush.horizontalGradient(listOf(c, c.copy(red = minOf(1f, c.red * 1.1f), green = minOf(1f, c.green + 0.25f), blue = minOf(1f, c.blue + 0.25f)), c), startX = left, endX = right),
                    Offset(left, y), Size(w, h), CornerRadius(3f, 3f),
                )
            } else {
                drawRoundRect(dim, Offset(left, y), Size(w, h), CornerRadius(3f, 3f))
            }
        }
    }
}

@Composable
private fun CoolantBar(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    val coolant = state.snapshot.coolantTempC
    val overheating = coolant != null && coolant >= WarningEvaluator.OVERHEAT_C
    val blink = rememberBlink(overheating)
    val valueColor = when {
        coolant == null -> colors.secondaryText
        overheating -> colors.danger
        coolant >= 100 -> colors.warning
        else -> colors.text
    }
    Column(modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.DeviceThermostat, "Temperatura del motor", tint = colors.text, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            // Escala de 40 °C (frío) a 120 °C (caliente).
            SegmentBar(
                coolant?.let { ((it - 40.0) / 80.0).toFloat() },
                Modifier.width(36.dp).fillMaxHeight().graphicsLayer { alpha = blink },
                bracketLeft = true,
            ) { p ->
                when {
                    p > 0.86f -> colors.danger
                    p > 0.74f -> colors.warning
                    else -> colors.primary
                }
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text("H", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                Text("C", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            UnitFormatter.temperature(rememberCountUp(coolant), state.preferences.units.temperature),
            color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = blink },
        )
    }
}

@Composable
private fun FuelBar(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val pct = s.fuelLevelPercent
    val low = pct != null && pct <= WarningEvaluator.LOW_FUEL_PERCENT
    val blink = rememberBlink(low, periodMs = 1_000)
    val tank = state.preferences.tankLiters
    val personal = state.personalLitersPer100Km
    // Con tus viajes registrados se usa tu consumo real; si no, el nominal del Civic 2013.
    val range = if (personal != null) RangeEstimator.estimateRangeKm(pct, personal, tank) else RangeEstimator.estimateRangeKm(pct, tankLiters = tank)
    val missing = pct?.let { tank * (100.0 - it.coerceIn(0.0, 100.0)) / 100.0 }
    Column(modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.LocalGasStation, "Gasolina", tint = colors.text, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text("F", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                Text("E", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            }
            Spacer(Modifier.width(6.dp))
            SegmentBar(
                pct?.let { (it / 100.0).toFloat() },
                Modifier.width(36.dp).fillMaxHeight().graphicsLayer { alpha = blink },
                bracketLeft = false,
            ) { p -> if (p < 0.14f) colors.danger else colors.primary }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            UnitFormatter.percent(rememberCountUp(pct)).replace(" ", ""),
            color = when {
                pct == null -> colors.secondaryText
                low -> colors.danger
                else -> colors.text
            },
            fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = blink },
        )
        Text(
            range?.let { "≈" + UnitFormatter.distance(it, state.preferences.units.distance) } ?: "≈ N/D",
            color = colors.text, fontSize = 15.sp, maxLines = 1,
        )
        Text(
            missing?.let { "faltan ≈${it.roundToInt()} L" } ?: "faltan N/D",
            color = colors.secondaryText, fontSize = 14.sp, maxLines = 1,
        )
    }
}

/** Fila inferior del tablero: ODO | cambio | TRIP A, sin cajas, como en el diseño. */
@Composable
private fun BottomInfoRow(state: VehicleUiState, odometerKm: Double?, onOpenVehicleTab: (VehicleTab) -> Unit, modifier: Modifier) {
    val distanceUnit = state.preferences.units.distance
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        InfoCell(
            "ODO", formatKm(odometerKm).replace(" km", ""), if (odometerKm != null) "km" else "",
            Modifier.weight(1f).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.MAINTENANCE) },
        )
        GearBadge(state, Modifier.width(88.dp).fillMaxHeight().padding(vertical = 3.dp))
        val trip = state.currentTrip
        InfoCell(
            "TRIP A",
            trip?.let { UnitFormatter.decimal(UnitFormatter.convertDistance(it.distanceKm, distanceUnit), 1) } ?: "Sin viaje",
            if (trip != null) distanceUnit.symbol else "",
            Modifier.weight(1f).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.TRIPS) },
        )
    }
}

@Composable
private fun InfoCell(label: String, value: String, unit: String, modifier: Modifier) {
    val colors = CivicTheme.colors
    Row(
        modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(label, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(10.dp))
        Text(value, color = if (value == UnitFormatter.NOT_AVAILABLE || unit.isEmpty()) colors.secondaryText else colors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, color = colors.text, fontSize = 17.sp)
        }
    }
}

/** Cambio actual (P R N D 2 1) en un paralelogramo de neón. */
@Composable
private fun GearBadge(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    val gear = state.snapshot.gear
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            val skew = size.width * 0.16f
            val path = Path().apply {
                moveTo(skew, 0f); lineTo(size.width, 0f); lineTo(size.width - skew, size.height); lineTo(0f, size.height); close()
            }
            drawPath(path, Color(0xFF1A0B0E))
            drawPath(path, colors.primary.copy(alpha = 0.25f), style = Stroke(8f))
            drawPath(path, colors.primary, style = Stroke(3f))
        }
        Text(
            gear?.label ?: "N/D",
            color = if (gear != null) colors.text else colors.secondaryText,
            fontSize = if (gear != null) 32.sp else 17.sp,
            fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
        )
    }
}

/** Tarjeta de música del HUD: portada roja, título, avance y controles grandes. */
@Composable
private fun HudMediaCard(
    nowPlaying: NowPlaying?,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenSource: () -> Unit,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    CivicCard(modifier, padding = 14.dp) {
        if (!hasPermission) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtBox(null, onOpenSource, 72.dp)
                Spacer(Modifier.width(12.dp))
                Text("Permite el acceso a notificaciones para ver lo que suena.", color = colors.text, fontSize = 16.sp)
            }
            Spacer(Modifier.weight(1f))
            CivicButton("Permitir acceso", onClick = onRequestPermission, icon = Icons.Outlined.MusicNote)
        } else {
            MediaContent(nowPlaying, onPlayPause, onNext, onPrevious, onOpenSource)
        }
    }
}

@Composable
private fun ArtBox(art: androidx.compose.ui.graphics.ImageBitmap?, onClick: () -> Unit, size: Dp) {
    val colors = CivicTheme.colors
    Box(
        Modifier.size(size)
            .drawBehind {
                val r = 14.dp.toPx()
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5A0B12), Color(0xFF1A0507))), cornerRadius = CornerRadius(r, r))
            }
            .neonFrame(colors.primary, corner = 14.dp, glow = 1f, fill = false)
            .clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Outlined.MusicNote, null, tint = colors.primary, modifier = Modifier.size(size * 0.6f))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.MediaContent(
    nowPlaying: NowPlaying?,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val colors = CivicTheme.colors
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val playing = nowPlaying?.isPlaying == true
    LaunchedEffect(playing) {
        while (playing) {
            now = SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArtBox(nowPlaying?.art, onOpenSource, 92.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                nowPlaying?.let { it.title ?: "Sin título" } ?: "Sin reproducción",
                color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val artist = nowPlaying?.artist
            if (!artist.isNullOrBlank()) {
                Text(artist, color = colors.secondaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Spacer(Modifier.weight(1f))
    val position = nowPlaying?.currentPositionMs(now)
    val duration = nowPlaying?.durationMs
    val fraction = if (position != null && duration != null && duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2
        drawLine(Color(0xFF3A3C42), Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        val x = size.width * fraction
        if (x > 0f) drawLine(colors.primary, Offset(0f, y), Offset(x, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(colors.primary.copy(alpha = 0.35f), 8.dp.toPx(), Offset(x.coerceAtLeast(6.dp.toPx()), y))
        drawCircle(colors.primary, 5.dp.toPx(), Offset(x.coerceAtLeast(6.dp.toPx()), y))
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        MediaButton(Icons.Filled.SkipPrevious, "Anterior", onPrevious, 58.dp)
        MediaButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Reproducir o pausar", onPlayPause, 66.dp, ring = true)
        MediaButton(Icons.Filled.SkipNext, "Siguiente", onNext, 58.dp)
    }
}

@Composable
private fun MediaButton(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp, ring: Boolean = false) {
    val colors = CivicTheme.colors
    Box(
        Modifier.size(size)
            .then(
                if (ring) Modifier.drawBehind {
                    val r = size.toPx() / 2
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF3A0A10), Color(0xFF0D0507))), r)
                    drawCircle(colors.primary.copy(alpha = 0.25f), r - 2.dp.toPx(), style = Stroke(7.dp.toPx()))
                    drawCircle(colors.primary, r - 2.dp.toPx(), style = Stroke(2.5.dp.toPx()))
                } else Modifier,
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = colors.text, modifier = Modifier.size(size * 0.62f))
    }
}

/** Datos rápidos de OBD2: RPM, temperatura del motor y consumo promedio. */
@Composable
private fun ObdCard(state: VehicleUiState, onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    CivicCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Memory, null, tint = colors.text, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(6.dp))
            Text("OBD", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            when {
                s.source.isSimulated -> Text("SIMULADO", color = colors.warning, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                state.isStale -> Text("DATOS VIEJOS", color = colors.warning, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                state.connection is ConnectionState.Connected -> Text("EN VIVO", color = colors.success, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        val stale = state.isStale
        ObdRow(Icons.Outlined.Speed, "RPM", UnitFormatter.rpm(s.rpm), "rpm", stale)
        ObdDivider()
        val coolant = s.coolantTempC
        ObdRow(
            Icons.Outlined.DeviceThermostat, "Temp. Motor", UnitFormatter.temperature(coolant, units.temperature, withSymbol = false), units.temperature.symbol, stale,
            alert = coolant != null && coolant >= WarningEvaluator.OVERHEAT_C,
        )
        ObdDivider()
        // Promedio del viaje en curso; si no hay, tu promedio personal de viajes anteriores.
        val tripAvg = state.currentTrip?.averageKmPerLiter
        val personalKmL = state.personalLitersPer100Km?.takeIf { it > 0 }?.let { 100.0 / it }
        val avg = tripAvg ?: personalKmL
        ObdRow(
            Icons.Outlined.LocalGasStation, "Consumo Prom.",
            if (avg == null) UnitFormatter.NOT_AVAILABLE else UnitFormatter.economy(avg, units.distance),
            UnitFormatter.economyUnit(units.distance), stale,
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ObdDivider() {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF5A5D63), Color.Transparent))),
    )
}

@Composable
private fun ObdRow(icon: ImageVector, label: String, value: String, unit: String, stale: Boolean, alert: Boolean = false) {
    val colors = CivicTheme.colors
    val blink = rememberBlink(alert)
    val na = value == UnitFormatter.NOT_AVAILABLE
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = colors.text, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = colors.text, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1)
        Text(
            value,
            color = when {
                alert -> colors.danger
                na || stale -> colors.secondaryText
                else -> colors.text
            },
            fontSize = 23.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = blink },
        )
        if (!na) {
            Spacer(Modifier.width(4.dp))
            Text(unit, color = colors.text, fontSize = 15.sp, maxLines = 1)
        }
    }
}

private fun formatMs(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

/**
 * Foto del Civic con efectos ligeros: entrada deslizándose, faros y calaveras
 * que se encienden con un destello al arrancar el motor y un brillo que
 * recorre la carrocería cada pocos segundos. Las posiciones de las luces son
 * fracciones de la imagen civic_hud_car (469 × 199, auto de tres cuartos mirando a la derecha).
 */
@Composable
private fun AnimatedCar(engineRunning: Boolean, slideIn: Boolean, modifier: Modifier) {
    val animate = LocalAnimationsEnabled.current
    val enter = remember { Animatable(if (slideIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (slideIn) enter.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }

    // Intensidad de las luces: destello al arrancar y luego encendidas suaves.
    val lights = remember { Animatable(if (engineRunning && IntroState.lastEngineRunning == true) 0.55f else 0f) }
    LaunchedEffect(engineRunning, animate) {
        // Se recuerda a nivel de proceso para no repetir el destello cada vez que se vuelve a Inicio.
        val previous = IntroState.lastEngineRunning
        IntroState.lastEngineRunning = engineRunning
        when {
            !engineRunning -> if (animate) lights.animateTo(0f, tween(500)) else lights.snapTo(0f)
            !animate -> lights.snapTo(0.55f)
            previous != true -> {
                if (slideIn && previous == null) delay(700)
                lights.snapTo(0f)
                lights.animateTo(1f, tween(110))
                lights.animateTo(0.25f, tween(130))
                lights.animateTo(1f, tween(110))
                lights.animateTo(0.55f, tween(700))
            }
        }
    }

    // Brillo que cruza la carrocería cada ~7 s.
    val sheen = remember { Animatable(-1f) }
    if (animate) {
        LaunchedEffect(Unit) {
            delay(if (slideIn) 1_400 else 2_500)
            while (true) {
                sheen.snapTo(0f)
                sheen.animateTo(1f, tween(1_300, easing = LinearEasing))
                sheen.snapTo(-1f)
                delay(7_000)
            }
        }
    }

    Box(
        modifier
            .aspectRatio(469f / 199f)
            .graphicsLayer {
                translationX = -size.width * 0.35f * (1f - enter.value)
                alpha = enter.value
            },
    ) {
        Image(
            painter = painterResource(R.drawable.civic_hud_car),
            contentDescription = "Civic negro",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                // Capa propia para que el brillo sólo pinte sobre el auto (SrcAtop).
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val p = sheen.value
                    if (p >= 0f) {
                        val w = size.width
                        val x = -0.3f * w + p * 1.6f * w
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
                                start = Offset(x - w * 0.12f, 0f), end = Offset(x + w * 0.12f, size.height * 0.4f),
                            ),
                            size = Size(w, size.height * 0.74f),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val l = lights.value
            if (l <= 0.01f) return@Canvas
            fun glow(cx: Float, cy: Float, radius: Float, color: Color, strength: Float) {
                val c = Offset(size.width * cx, size.height * cy)
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = strength * l), Color.Transparent), center = c, radius = size.width * radius),
                    radius = size.width * radius, center = c,
                )
            }
            // Faros delanteros (lado derecho de la foto) y calavera trasera (izquierda).
            glow(0.64f, 0.53f, 0.09f, Color(0xFFE8F4FF), 0.75f)
            glow(0.62f, 0.53f, 0.03f, Color.White, 0.9f)
            glow(0.94f, 0.55f, 0.06f, Color(0xFFE8F4FF), 0.75f)
            glow(0.035f, 0.40f, 0.05f, Color(0xFFFF2030), 0.85f)
        }
    }
}

/** Tarjeta pequeña con el próximo servicio: verde, ámbar o roja según lo que falta. */
@Composable
private fun ServicePill(status: MaintenanceStatus, onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val tint = when (status.level) {
        MaintenanceLevel.DUE -> colors.danger
        MaintenanceLevel.SOON -> colors.warning
        else -> colors.success
    }
    val blink = rememberBlink(status.level == MaintenanceLevel.DUE, periodMs = 1_000)
    Row(
        modifier.clip(RoundedCornerShape(50)).background(colors.card.copy(alpha = 0.92f))
            .border(1.dp, tint.copy(alpha = 0.6f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Build, null, tint = tint, modifier = Modifier.size(20.dp).graphicsLayer { alpha = blink })
        Spacer(Modifier.width(8.dp))
        Text(status.reminderText(), color = colors.text, fontSize = 17.sp, maxLines = 1)
    }
}


fun connectionLabel(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> "Conectado · ${state.description}" + (state.protocol?.let { " · $it" } ?: "")
    is ConnectionState.Connecting -> "Conectando a ${state.target} (intento ${state.attempt})"
    is ConnectionState.Initializing -> "Inicializando: ${state.step}"
    is ConnectionState.Reconnecting -> "Reconectando en ${state.nextRetryMs / 1000} s (intento ${state.attempt})"
    is ConnectionState.Failed -> "Error: ${state.reason}"
    ConnectionState.Disconnected -> "Desconectado"
}
