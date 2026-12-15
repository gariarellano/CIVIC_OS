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
        Column(Modifier.width(280.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ClockCard(state, Modifier.fillMaxWidth().height(156.dp))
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
        Column(Modifier.width(312.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        Text(TimeFormat.time(state.nowMs), color = colors.text, fontSize = 54.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            TimeFormat.date(state.nowMs).replaceFirstChar { it.titlecase(Locale.forLanguageTag("es-MX")) },
            color = colors.secondaryText, fontSize = 18.sp, maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Thermostat, null, tint = colors.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(6.dp))
            val outside = state.snapshot.outsideTempC
            Text("Exterior ", color = colors.secondaryText, fontSize = 18.sp)
            Text(
                UnitFormatter.temperature(outside, state.preferences.units.temperature),
                color = if (outside == null) colors.secondaryText else colors.text,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
    }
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

    Column(modifier) {
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            CoolantBar(state, Modifier.width(112.dp).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) })
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val speedMax = if (units.speed == SpeedUnit.KMH) 220f else 140f
                Speedometer(
                    value = s.speedKmh?.let { UnitFormatter.convertSpeed(it, units.speed).toFloat() },
                    maxValue = speedMax,
                    modifier = Modifier.fillMaxSize(),
                )
                // Velocidad digital.
                Column(
                    Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val speed = s.speedKmh
                    Text(
                        speed?.let { UnitFormatter.convertSpeed(it, units.speed).roundToInt().toString() } ?: UnitFormatter.NOT_AVAILABLE,
                        color = if (speed == null) colors.secondaryText else colors.text,
                        fontSize = if (speed == null) 48.sp else 80.sp,
                        fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1,
                    )
                    Text(units.speed.symbol, color = colors.secondaryText, fontSize = 18.sp)
                }
                AnimatedCar(
                    // Con datos obsoletos el motor cuenta como apagado: así, al reconectar
                    // con el motor en marcha, se detecta el arranque y se encienden las luces.
                    engineRunning = s.engineRunning == true && !state.isStale,
                    slideIn = firstShow && animate,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.86f),
                )
                val warning = state.warnings.firstOrNull()
                if (warning != null) {
                    val critical = warning == VehicleWarning.OVERHEATING || warning == VehicleWarning.LOW_BATTERY
                    val tint = if (critical) colors.danger else colors.warning
                    val blink = rememberBlink(critical)
                    Box(
                        Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = blink }.clip(RoundedCornerShape(50))
                            .background(Color(0xE6140A0D)).border(1.dp, tint, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text("⚠ ${warning.label}" + if (s.source.isSimulated) " (simulado)" else "", color = tint, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                } else {
                    state.nextService?.let { next ->
                        ServicePill(next, onClick = { onOpenVehicleTab(VehicleTab.MAINTENANCE) }, modifier = Modifier.align(Alignment.TopCenter))
                    }
                }
            }
            FuelBar(state, Modifier.width(124.dp).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.TRIPS) })
        }
        Spacer(Modifier.height(6.dp))
        BottomInfoRow(state, odometerKm, onOpenVehicleTab, Modifier.fillMaxWidth().height(52.dp))
    }
}

/**
 * Arco del velocímetro: 220° abierto hacia abajo, marcas cada 10 y números
 * cada 20. Lo fijo (marcas y números) se guarda en caché; sólo el arco rojo
 * se redibuja cuando cambia la velocidad.
 */
@Composable
private fun Speedometer(value: Float?, maxValue: Float, modifier: Modifier) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val target = ((value ?: 0f) / maxValue).coerceIn(0f, 1f)
    val progress by animateFloatAsState(target, if (animate) tween(350) else snap(), label = "speed")
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = colors.secondaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val start = 160f
    val sweep = 220f
    Box(
        modifier.drawWithCache {
            val radius = minOf(size.width / 2f, size.height * 0.56f) - 14.dp.toPx()
            val center = Offset(size.width / 2f, radius + 14.dp.toPx())
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
                        val labels = (0..maxValue.toInt() step 20).map { v ->
                val angle = Math.toRadians((start + sweep * v / maxValue).toDouble())
                val layout = measurer.measure(v.toString(), labelStyle)
                val r = radius - 34.dp.toPx()
                val pos = Offset(
                    center.x + (r * cos(angle)).toFloat() - layout.size.width / 2f,
                    center.y + (r * sin(angle)).toFloat() - layout.size.height / 2f,
                )
                layout to pos
            }
            val ticks = (0..(maxValue / 10).toInt()).map { i ->
                val angle = Math.toRadians((start + sweep * i * 10 / maxValue).toDouble())
                val major = i % 2 == 0
                val outer = radius - 8.dp.toPx()
                val inner = outer - (if (major) 14.dp else 7.dp).toPx()
                Triple(
                    Offset(center.x + (outer * cos(angle)).toFloat(), center.y + (outer * sin(angle)).toFloat()),
                    Offset(center.x + (inner * cos(angle)).toFloat(), center.y + (inner * sin(angle)).toFloat()),
                    major,
                )
            }
            val trackWidth = 10.dp.toPx()
            onDrawBehind {
                // Halo rojo tenue detrás del velocímetro.
                drawCircle(
                    Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.14f), Color.Transparent), center = center, radius = radius * 1.1f),
                    radius = radius * 1.1f, center = center,
                )
                // Aro exterior fino.
                drawArc(colors.primary.copy(alpha = 0.35f), start - 4f, sweep + 8f, false, Offset(arcTopLeft.x - 6.dp.toPx(), arcTopLeft.y - 6.dp.toPx()),
                    Size(arcSize.width + 12.dp.toPx(), arcSize.height + 12.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                // Pista.
                drawArc(Color(0xFF2A1418), start, sweep, false, arcTopLeft, arcSize, style = Stroke(trackWidth, cap = StrokeCap.Round))
                ticks.forEach { (a, b, major) ->
                    drawLine(if (major) colors.text.copy(alpha = 0.85f) else colors.secondaryText.copy(alpha = 0.5f), a, b, strokeWidth = if (major) 3f else 2f)
                }
                labels.forEach { (layout, pos) -> drawText(layout, topLeft = pos) }
                if (progress > 0.002f) {
                    // Resplandor sin blur: trazos más anchos y transparentes debajo del arco.
                    for (i in 3 downTo 1) {
                        drawArc(colors.primary.copy(alpha = 0.09f), start, sweep * progress, false, arcTopLeft, arcSize,
                            style = Stroke(trackWidth + i * 7.dp.toPx(), cap = StrokeCap.Round))
                    }
                    drawArc(
                        Brush.sweepGradient(listOf(Color(0xFF8A0A14), colors.primary, Color(0xFFFF6A70), Color(0xFF8A0A14)), center = center),
                        start, sweep * progress, false, arcTopLeft, arcSize, style = Stroke(trackWidth, cap = StrokeCap.Round),
                    )
                    // Punta brillante.
                    val tip = Math.toRadians((start + sweep * progress).toDouble())
                    drawCircle(Color.White, 4.dp.toPx(), Offset(center.x + (radius * cos(tip)).toFloat(), center.y + (radius * sin(tip)).toFloat()))
                }
            }
        },
    )
}

/**
 * Barra vertical por segmentos (de abajo hacia arriba). [fraction] null deja
 * todos los segmentos apagados (N/D). [colorAt] da el color de cada segmento
 * según su posición 0..1.
 */
@Composable
private fun SegmentBar(fraction: Float?, modifier: Modifier, segments: Int = 12, colorAt: (Float) -> Color) {
    val dim = Color(0xFF2A1418)
    Canvas(modifier) {
        val gap = 4.dp.toPx()
        val h = (size.height - gap * (segments - 1)) / segments
        val lit = fraction?.let { (it.coerceIn(0f, 1f) * segments).roundToInt() } ?: 0
        for (i in 0 until segments) {
            val y = size.height - (i + 1) * h - i * gap
            val on = i < lit
            val c = colorAt((i + 0.5f) / segments)
            // Segmento inclinado (paralelogramo) como en el tablero HUD.
            val skew = size.width * 0.18f
            val path = Path().apply {
                moveTo(skew, y); lineTo(size.width, y); lineTo(size.width - skew, y + h); lineTo(0f, y + h); close()
            }
            drawPath(path, if (on) c else dim)
            if (on) drawPath(path, c.copy(alpha = 0.35f), style = Stroke(5f))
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
        Icon(Icons.Outlined.DeviceThermostat, "Temperatura del motor", tint = colors.primary, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text("H", color = colors.danger, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("C", color = colors.secondaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            // Escala de 40 °C (frío) a 120 °C (caliente).
            SegmentBar(
                coolant?.let { ((it - 40.0) / 80.0).toFloat() },
                Modifier.width(30.dp).fillMaxHeight().graphicsLayer { alpha = blink },
            ) { p ->
                when {
                    p > 0.86f -> colors.danger
                    p > 0.74f -> colors.warning
                    else -> colors.primary
                }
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
        Icon(Icons.Outlined.LocalGasStation, "Gasolina", tint = colors.primary, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            SegmentBar(
                pct?.let { (it / 100.0).toFloat() },
                Modifier.width(30.dp).fillMaxHeight().graphicsLayer { alpha = blink },
            ) { p -> if (p < 0.14f) colors.danger else colors.primary }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text("F", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("E", color = colors.danger, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            UnitFormatter.percent(rememberCountUp(pct)).replace(" ", ""),
            color = when {
                pct == null -> colors.secondaryText
                low -> colors.danger
                else -> colors.text
            },
            fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = blink },
        )
        Text(
            range?.let { "≈" + UnitFormatter.distance(it, state.preferences.units.distance) } ?: "≈ N/D",
            color = colors.secondaryText, fontSize = 15.sp, maxLines = 1,
        )
        Text(
            missing?.let { "faltan ≈${it.roundToInt()} L" } ?: "faltan N/D",
            color = colors.secondaryText, fontSize = 15.sp, maxLines = 1,
        )
    }
}

/** Fila inferior del tablero: ODO | cambio | TRIP A. */
@Composable
private fun BottomInfoRow(state: VehicleUiState, odometerKm: Double?, onOpenVehicleTab: (VehicleTab) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val distanceUnit = state.preferences.units.distance
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        InfoCell(
            "ODO", formatKm(odometerKm).replace(" km", ""), if (odometerKm != null) "km" else "",
            Modifier.weight(1f).fillMaxHeight().clickable { onOpenVehicleTab(VehicleTab.MAINTENANCE) },
        )
        GearBadge(state, Modifier.width(92.dp).fillMaxHeight())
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
        modifier.neonFrame(colors.primary, corner = 10.dp, glow = 0.4f).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(label, color = colors.secondaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Text(value, color = if (value == UnitFormatter.NOT_AVAILABLE || unit.isEmpty()) colors.secondaryText else colors.text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, color = colors.secondaryText, fontSize = 15.sp)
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

/** Tarjeta de música compacta del HUD. */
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
            Text("Música", color = colors.secondaryText, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text("Permite el acceso a notificaciones para ver y controlar lo que suena.", color = colors.text, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            CivicButton("Permitir acceso", onClick = onRequestPermission, icon = Icons.Outlined.MusicNote)
        } else {
            MediaContent(nowPlaying, onPlayPause, onNext, onPrevious, onOpenSource)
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
    run {
        var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
        val playing = nowPlaying?.isPlaying == true
        LaunchedEffect(playing) {
            while (playing) {
                now = SystemClock.elapsedRealtime()
                delay(1_000)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val art = nowPlaying?.art
            Box(
                Modifier.size(82.dp).neonFrame(colors.primary, corner = 12.dp, glow = 0.6f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenSource),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Outlined.MusicNote, null, tint = colors.primary, modifier = Modifier.size(42.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    nowPlaying?.let { it.title ?: "Sin título" } ?: "Sin reproducción",
                    color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    nowPlaying?.artist ?: if (nowPlaying == null) "Pon música en cualquier app" else "",
                    color = colors.secondaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        val position = nowPlaying?.currentPositionMs(now)
        val duration = nowPlaying?.durationMs
        LinearMeter(
            if (position != null && duration != null && duration > 0) position.toFloat() / duration else 0f,
            colors.primary, height = 5.dp,
        )
        Row(Modifier.fillMaxWidth()) {
            Text(position?.let(::formatMs) ?: "0:00", color = colors.secondaryText, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(duration?.let(::formatMs) ?: "0:00", color = colors.secondaryText, fontSize = 14.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            MediaButton(Icons.Filled.SkipPrevious, "Anterior", onPrevious, 50.dp)
            MediaButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Reproducir o pausar", onPlayPause, 60.dp, ring = true)
            MediaButton(Icons.Filled.SkipNext, "Siguiente", onNext, 50.dp)
        }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp, ring: Boolean = false) {
    val colors = CivicTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (ring) Modifier.background(colors.primary.copy(alpha = 0.16f)).border(2.dp, colors.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = colors.text, modifier = Modifier.size(size * 0.62f))
    }
}

private fun formatMs(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

/** Datos rápidos de OBD2: RPM, temperatura del motor y consumo promedio. */
@Composable
private fun ObdCard(state: VehicleUiState, onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    CivicCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("DATOS OBD2", color = colors.secondaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            when {
                s.source.isSimulated -> Text("SIMULADO", color = colors.warning, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                state.isStale -> Text("DATOS VIEJOS", color = colors.warning, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                state.connection is ConnectionState.Connected -> Text("EN VIVO", color = colors.success, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        val stale = state.isStale
        ObdRow(Icons.Outlined.Speed, "RPM", UnitFormatter.rpm(s.rpm), stale)
        Spacer(Modifier.weight(1f))
        val coolant = s.coolantTempC
        ObdRow(
            Icons.Outlined.DeviceThermostat, "Temp. motor", UnitFormatter.temperature(coolant, units.temperature), stale,
            alert = coolant != null && coolant >= WarningEvaluator.OVERHEAT_C,
        )
        Spacer(Modifier.weight(1f))
        // Promedio del viaje en curso; si no hay, tu promedio personal de viajes anteriores.
        val tripAvg = state.currentTrip?.averageKmPerLiter
        val personalKmL = state.personalLitersPer100Km?.takeIf { it > 0 }?.let { 100.0 / it }
        val avg = tripAvg ?: personalKmL
        ObdRow(
            Icons.Outlined.LocalGasStation, "Consumo prom.",
            if (avg == null) UnitFormatter.NOT_AVAILABLE else "${UnitFormatter.economy(avg, units.distance)} ${UnitFormatter.economyUnit(units.distance)}",
            stale,
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ObdRow(icon: ImageVector, label: String, value: String, stale: Boolean, alert: Boolean = false) {
    val colors = CivicTheme.colors
    val blink = rememberBlink(alert)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1)
        Text(
            value,
            color = when {
                alert -> colors.danger
                value == UnitFormatter.NOT_AVAILABLE || stale -> colors.secondaryText
                else -> colors.text
            },
            fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = blink },
        )
    }
}

/**
 * Foto del Civic con efectos ligeros: entrada deslizándose, faros y calaveras
 * que se encienden con un destello al arrancar el motor y un brillo que
 * recorre la carrocería cada pocos segundos. Las posiciones de las luces son
 * fracciones de la imagen civic_hero (900 × 575, auto mirando a la izquierda).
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
            .aspectRatio(900f / 575f)
            .graphicsLayer {
                translationX = -size.width * 0.35f * (1f - enter.value)
                alpha = enter.value
            },
    ) {
        Image(
            painter = painterResource(R.drawable.civic_hero),
            contentDescription = "Honda Civic 2013 negro",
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
            // Faro delantero (izquierda) y su haz.
            glow(0.255f, 0.43f, 0.11f, Color(0xFFE8F4FF), 0.85f)
            glow(0.215f, 0.44f, 0.035f, Color.White, 1f)
            glow(0.34f, 0.405f, 0.03f, Color(0xFFFFB347), 0.7f)
            // Luz de la defensa delantera.
            glow(0.12f, 0.6f, 0.05f, Color(0xFFE8F4FF), 0.35f)
            // Calavera trasera (extremo derecho).
            glow(0.975f, 0.18f, 0.07f, Color(0xFFFF2030), 0.9f)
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
