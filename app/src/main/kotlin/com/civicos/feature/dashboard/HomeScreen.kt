package com.civicos.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.R
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.IntroState
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.SweepArch
import com.civicos.core.designsystem.contentOn
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.designsystem.rememberBlink
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.GearPosition
import com.civicos.core.model.HondaReading
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.Severity
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.VehicleWarning
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.shell.HealthTab
import com.civicos.feature.shell.Routes
import com.civicos.feature.shell.VehicleUiState
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.LauncherViewModel
import com.civicos.media.NowPlayingCard
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Inicio: el tablero (arco de RPM, velocidad, palanca y foto del auto) manda; debajo la
 * música y Sport, y a la derecha el tanque de gasolina con los accesos a otras apps.
 */
@Composable
fun HomeScreen(
    state: VehicleUiState,
    launcher: LauncherViewModel,
    sportOn: Boolean,
    onSportChange: (Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    onOpenShortcut: (DockShortcut) -> Unit,
) {
    val nowPlaying by launcher.nowPlaying.collectAsStateWithLifecycle()
    val hasMediaPermission by launcher.hasMediaPermission.collectAsStateWithLifecycle()
    val apps by launcher.apps.collectAsStateWithLifecycle()
    val choices by launcher.dockChoices.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Se reconstruye al despertar el estéreo para repetir la presentación.
            key(IntroState.wakeEpoch) {
                Cluster(state, onOpenRoute, Modifier.fillMaxWidth().weight(1f))
            }
            Row(Modifier.fillMaxWidth().height(168.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                NowPlayingCard(
                    nowPlaying = nowPlaying,
                    hasPermission = hasMediaPermission,
                    onRequestPermission = launcher::openMediaPermission,
                    onPlayPause = launcher::playPause,
                    onNext = launcher::next,
                    onPrevious = launcher::previous,
                    onOpenSource = launcher::openMediaSource,
                    modifier = Modifier.weight(1.15f).fillMaxHeight(),
                )
                SportSlab(
                    sportOn, onSportChange, onOpenDashboard = { onOpenRoute(Routes.sport()) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        Column(Modifier.width(264.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val s = state.snapshot
            val personal = state.personalLitersPer100Km
            val tank = state.preferences.tankLiters
            val range = if (personal != null) RangeEstimator.estimateRangeKm(s.fuelLevelPercent, personal, tank)
            else RangeEstimator.estimateRangeKm(s.fuelLevelPercent, tankLiters = tank)
            FuelTank(
                levelPercent = s.fuelLevelPercent,
                tankLiters = tank,
                rangeText = range?.let { UnitFormatter.distance(it, state.preferences.units.distance) },
                onClick = { onOpenRoute(Routes.TRIPS) },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            FavoritesRow(
                shortcuts = HOME_FAVORITES,
                iconFor = { launcher.iconFor(it, apps, choices) },
                onOpen = onOpenShortcut,
                onLongPress = launcher::repickShortcut,
                modifier = Modifier.fillMaxWidth().height(168.dp),
            )
        }
    }
}

private val HOME_FAVORITES = listOf(DockShortcut.MAPS, DockShortcut.WAZE, DockShortcut.ANDROID_AUTO, DockShortcut.CAMERA)

private const val RPM_MAX = 8_000f
private const val RPM_HOT = 6_000f
private val RPM_MARKS = (0..8).map { it / 8f to "$it" }

@Composable
private fun Cluster(state: VehicleUiState, onOpenRoute: (String) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    val animate = LocalAnimationsEnabled.current
    // La presentación (auto entrando y barrido del arco) se hace una vez por arranque.
    val firstShow = remember { val first = !IntroState.played; IntroState.played = true; first }

    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            SweepArch(
                fraction = s.rpm?.let { (it / RPM_MAX).toFloat() },
                marks = RPM_MARKS,
                hotFrom = RPM_HOT / RPM_MAX,
                startupSweep = firstShow,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.align(Alignment.BottomEnd).padding(end = 148.dp).fillMaxWidth(0.43f),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedCar(
                    // Con datos obsoletos (auto apagado) el motor cuenta como apagado: al volver
                    // se detecta el arranque y se encienden las luces.
                    engineRunning = s.engineRunning == true && !state.isStale,
                    slideIn = firstShow && animate,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 106.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    val speed = UnitFormatter.speed(s.speedKmh, units.speed)
                    Text(
                        speed, color = if (s.speedKmh == null) colors.secondaryText else colors.text,
                        style = figureStyle(if (s.speedKmh == null) 84.sp else 144.sp), maxLines = 1,
                    )
                    Text(
                        units.speed.symbol, color = colors.secondaryText, fontSize = 20.sp,
                        modifier = Modifier.padding(start = 8.dp, bottom = 22.dp),
                    )
                }
                LeverStrip(s.gear, s.brakePressed, s.agedReadings[HondaReading.GEAR])
            }
            ClusterNotice(state, onOpenRoute, Modifier.align(Alignment.TopCenter).padding(top = 104.dp))
        }
        Spacer(Modifier.height(16.dp))
        Readouts(state, onClick = { onOpenRoute(Routes.health()) })
    }
}

/** Posiciones de la palanca, como en el tablero del auto. Sin lectura no se ilumina ninguna. */
@Composable
private fun LeverStrip(gear: GearPosition?, brakePressed: Boolean?, ageSeconds: Int?) {
    val colors = CivicTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (gear == null) {
            Text("Palanca N/D", color = colors.secondaryText, fontSize = 20.sp, modifier = Modifier.height(44.dp).wrapContentHeight())
        } else {
            GearPosition.entries.forEach { g ->
                val on = g == gear
                Box(
                    Modifier.height(44.dp).widthIn(min = 34.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (!on) Color.Transparent else if (ageSeconds == null) colors.primary else colors.outline).padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        g.label, color = if (!on) colors.secondaryText.copy(alpha = 0.7f) else if (ageSeconds == null) contentOn(colors.primary) else colors.text,
                        style = figureStyle(if (on) 32.sp else 23.sp),
                    )
                }
            }
        }
        if (gear != null && ageSeconds != null) {
            Text("hace $ageSeconds s", color = colors.secondaryText, fontSize = 17.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (brakePressed == true) {
            Spacer(Modifier.width(14.dp))
            Text("Freno", color = colors.danger, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Lo más urgente que hay que decir, o cómo empezar si el auto todavía no está conectado. */
@Composable
private fun ClusterNotice(state: VehicleUiState, onOpenRoute: (String) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val warning = state.warnings.firstOrNull()
    val service = state.nextService?.takeIf { it.level == MaintenanceLevel.DUE || it.level == MaintenanceLevel.SOON }
    val (text, tint, route) = when {
        warning != null -> Triple(
            warning.label + if (state.snapshot.source.isSimulated) " (simulado)" else "",
            if (warning in CRITICAL) colors.danger else colors.warning, Routes.health(),
        )
        state.snapshot.source == DataSourceType.NONE && state.connection is ConnectionState.Disconnected ->
            Triple("Conecta tu escáner para ver el auto", colors.primary, Routes.OBD)
        service != null -> Triple(
            service.reminderText(), if (service.level == MaintenanceLevel.DUE) colors.danger else colors.warning,
            Routes.health(HealthTab.MAINTENANCE),
        )
        else -> return
    }
    val blink = rememberBlink(warning != null && warning in CRITICAL)
    Text(
        text, color = contentOn(tint), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = modifier.graphicsLayer { alpha = blink }.clip(RoundedCornerShape(8.dp)).background(tint)
            .clickable { onOpenRoute(route) }.padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

private val CRITICAL = setOf(VehicleWarning.OVERHEATING, VehicleWarning.LOW_BATTERY)

/** Lo que conviene vigilar sin salir de Inicio. */
@Composable
private fun Readouts(state: VehicleUiState, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val unit = state.preferences.units.temperature
    val coolant = s.coolantTempC
    val voltage = s.batteryVoltage
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp)) {
        Readout(
            "Motor", UnitFormatter.temperature(coolant, unit),
            when {
                coolant == null -> colors.secondaryText
                coolant >= WarningEvaluator.OVERHEAT_C -> colors.danger
                coolant >= 100 -> colors.warning
                else -> colors.text
            },
        )
        Readout("Transmisión", UnitFormatter.temperature(s.transmissionTempC, unit), if (s.transmissionTempC == null) colors.secondaryText else colors.text, s.agedReadings[HondaReading.TRANSMISSION_TEMP])
        val charge = BatteryHealthEvaluator.assess(voltage, s.engineRunning).severity
        Readout(
            "Batería", UnitFormatter.voltage(voltage),
            when {
                voltage == null -> colors.secondaryText
                charge == Severity.OK || charge == Severity.UNKNOWN -> colors.text
                else -> colors.severity(charge)
            },
        )
        Readout(
            "Aire", when (s.acOn) { true -> "Encendido"; false -> "Apagado"; null -> UnitFormatter.NOT_AVAILABLE },
            if (s.acOn == true) colors.primary else if (s.acOn == null) colors.secondaryText else colors.text,
            s.agedReadings[HondaReading.AC],
        )
    }
}

@Composable
private fun RowScope.Readout(label: String, value: String, color: Color, ageSeconds: Int? = null) {
    val colors = CivicTheme.colors
    Column(Modifier.weight(1f)) {
        // Un dato de hace más de 5 s lo dice: nunca pasa por recién leído.
        Text(
            if (ageSeconds == null) label else "$label, hace $ageSeconds s",
            color = colors.secondaryText, fontSize = 17.sp, maxLines = 1,
        )
        Text(value, color = color, style = figureStyle(31.sp), maxLines = 1)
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

/** Estado de la conexión en palabras del usuario. */
fun connectionLabel(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> "Conectado con ${state.description}"
    is ConnectionState.Connecting -> "Conectando con ${state.target}"
    is ConnectionState.Initializing -> "Hablando con la computadora del auto"
    is ConnectionState.Reconnecting -> "Buscando el auto. Reintenta en ${state.nextRetryMs / 1000} s"
    is ConnectionState.Failed -> "No se pudo conectar: ${state.reason}"
    ConnectionState.Disconnected -> "Sin conexión"
}
