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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Inicio: el tablero (arco de RPM con la velocidad y el auto al centro) manda; debajo la
 * música y el viaje, y a la derecha el tanque de gasolina con los accesos a otras apps.
 */
@Composable
fun HomeScreen(
    state: VehicleUiState,
    launcher: LauncherViewModel,
    onOpenRoute: (String) -> Unit,
    onOpenShortcut: (DockShortcut) -> Unit,
    /** Versión publicada que falta instalar, o null. */
    newVersion: String?,
) {
    // Se mira antes de que el tablero marque la presentación como vista.
    val intro = remember { !IntroState.played }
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
                TripCard(
                    state.currentTrip, state.preferences.units.distance, homeNotice(state, newVersion), onOpenRoute,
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
                fillUp = intro,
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
            Row(Modifier.align(Alignment.TopCenter).padding(top = 80.dp), verticalAlignment = Alignment.Bottom) {
                val unitModifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 20.dp)
                // El mismo rótulo invisible a la izquierda deja la cifra justo al centro.
                Text(units.speed.symbol, color = Color.Transparent, fontSize = 20.sp, modifier = unitModifier.clearAndSetSemantics {})
                Text(
                    UnitFormatter.speed(s.speedKmh, units.speed), color = if (s.speedKmh == null) colors.secondaryText else colors.text,
                    style = figureStyle(if (s.speedKmh == null) 84.sp else 124.sp), maxLines = 1,
                )
                Text(units.speed.symbol, color = colors.secondaryText, fontSize = 20.sp, modifier = unitModifier)
            }
            Box(Modifier.align(Alignment.BottomCenter).offset(y = 16.dp).width(330.dp), contentAlignment = Alignment.BottomCenter) {
                LightRoad(speedKmh = s.speedKmh.takeIf { !state.isStale }, modifier = Modifier.fillMaxWidth().aspectRatio(CAR_RATIO))
                AnimatedCar(
                    // Con datos obsoletos (auto apagado) el motor cuenta como apagado: al volver
                    // se detecta el arranque y se encienden las luces.
                    engineRunning = s.engineRunning == true && !state.isStale,
                    reveal = firstShow && animate,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LeverStrip(
                s.gear, s.brakePressed, s.agedReadings[HondaReading.GEAR],
                Modifier.align(Alignment.BottomStart).padding(start = 84.dp),
            )
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 112.dp), horizontalAlignment = Alignment.End) {
                Text("RPM", color = colors.secondaryText, fontSize = 17.sp)
                Text(
                    s.rpm?.let { "%,d".format(Locale.US, it.roundToInt()) } ?: UnitFormatter.NOT_AVAILABLE,
                    color = if (s.rpm == null) colors.secondaryText else colors.text, style = figureStyle(42.sp), maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Readouts(state, arrive = firstShow && animate, onClick = { onOpenRoute(Routes.health()) })
    }
}

/** Posiciones de la palanca, como en el tablero del auto. Sin lectura no se ilumina ninguna. */
@Composable
private fun LeverStrip(gear: GearPosition?, brakePressed: Boolean?, ageSeconds: Int?, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (brakePressed == true) Text("Freno", color = colors.danger, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (gear != null && ageSeconds != null) Text("hace $ageSeconds s", color = colors.secondaryText, fontSize = 17.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (gear == null) {
                Text("Palanca N/D", color = colors.secondaryText, fontSize = 20.sp, modifier = Modifier.height(44.dp).wrapContentHeight())
            } else {
                GearPosition.entries.forEach { g ->
                    val on = g == gear
                    Box(
                        Modifier.height(44.dp).widthIn(min = 32.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (!on) Color.Transparent else if (ageSeconds == null) colors.primary else colors.outline).padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            g.label, color = if (!on) colors.secondaryText.copy(alpha = 0.8f) else if (ageSeconds == null) contentOn(colors.primary) else colors.text,
                            style = figureStyle(if (on) 32.sp else 23.sp),
                        )
                    }
                }
            }
        }
    }
}

/** Lo más urgente que hay que decir, o cómo empezar si el auto todavía no está conectado. */
@Composable
@ReadOnlyComposable
private fun homeNotice(state: VehicleUiState, newVersion: String?): HomeNotice? {
    val colors = CivicTheme.colors
    val warning = state.warnings.firstOrNull { it in CRITICAL } ?: state.warnings.firstOrNull()
    val service = state.nextService?.takeIf { it.level == MaintenanceLevel.DUE || it.level == MaintenanceLevel.SOON }
    return when {
        warning != null -> HomeNotice(
            warning.label + if (state.snapshot.source.isSimulated) " (simulado)" else "",
            if (warning in CRITICAL) colors.danger else colors.warning, Routes.health(), critical = warning in CRITICAL,
        )
        state.snapshot.source == DataSourceType.NONE && state.connection is ConnectionState.Disconnected ->
            HomeNotice("Conecta tu escáner para ver el auto", colors.primary, Routes.OBD, critical = false)
        service != null -> HomeNotice(
            service.reminderText(), if (service.level == MaintenanceLevel.DUE) colors.danger else colors.warning,
            Routes.health(HealthTab.MAINTENANCE), critical = false,
        )
        // Lo último en importancia y sólo con el auto parado: se instala así.
        newVersion != null && (state.snapshot.speedKmh ?: 0.0) < 1.0 ->
            HomeNotice("Hay una versión nueva: $newVersion", colors.primary, Routes.SETTINGS, critical = false)
        else -> null
    }
}

private val CRITICAL = setOf(VehicleWarning.OVERHEATING, VehicleWarning.LOW_BATTERY)

/** Lo que conviene vigilar sin salir de Inicio. */
@Composable
private fun Readouts(state: VehicleUiState, arrive: Boolean, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val unit = state.preferences.units.temperature
    val coolant = s.coolantTempC
    val voltage = s.batteryVoltage
    val enter = remember { Animatable(if (arrive) 0f else 1f) }
    LaunchedEffect(Unit) { if (arrive) enter.animateTo(1f, tween(1_300, delayMillis = 500, easing = LinearEasing)) }
    /** Cada dato entra un poco después que el anterior. */
    fun step(index: Int): () -> Float = { ((enter.value - index * 0.2f) / 0.4f).coerceIn(0f, 1f) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp)) {
        Readout(
            step(0), "Motor", UnitFormatter.temperature(coolant, unit),
            when {
                coolant == null -> colors.secondaryText
                coolant >= WarningEvaluator.OVERHEAT_C -> colors.danger
                coolant >= 100 -> colors.warning
                else -> colors.text
            },
        )
        Readout(step(1), "Transmisión", UnitFormatter.temperature(s.transmissionTempC, unit), if (s.transmissionTempC == null) colors.secondaryText else colors.text, s.agedReadings[HondaReading.TRANSMISSION_TEMP])
        val charge = BatteryHealthEvaluator.assess(voltage, s.engineRunning).severity
        Readout(
            step(2), "Batería", UnitFormatter.voltage(voltage),
            when {
                voltage == null -> colors.secondaryText
                charge == Severity.OK || charge == Severity.UNKNOWN -> colors.text
                else -> colors.severity(charge)
            },
        )
        Readout(
            step(3), "Aire", when (s.acOn) { true -> "Encendido"; false -> "Apagado"; null -> UnitFormatter.NOT_AVAILABLE },
            if (s.acOn == true) colors.accent else if (s.acOn == null) colors.secondaryText else colors.text,
            s.agedReadings[HondaReading.AC],
        )
    }
}

@Composable
private fun RowScope.Readout(shown: () -> Float, label: String, value: String, color: Color, ageSeconds: Int? = null) {
    val colors = CivicTheme.colors
    Column(
        Modifier.weight(1f).graphicsLayer {
            alpha = shown()
            translationY = (1f - shown()) * 18.dp.toPx()
        },
    ) {
        // Un dato de hace más de 5 s lo dice: nunca pasa por recién leído.
        Text(
            if (ageSeconds == null) label else "$label, hace $ageSeconds s",
            color = colors.secondaryText, fontSize = 17.sp, maxLines = 1,
        )
        Text(value, color = color, style = figureStyle(31.sp), maxLines = 1)
    }
}

private const val CAR_RATIO = 900f / 575f

/**
 * Camino de luz bajo el auto. Sus líneas corren hacia atrás a la velocidad real: parado, o sin
 * lectura, se quedan quietas y no gastan nada. Va en la dirección en que apunta la foto.
 */
@Composable
private fun LightRoad(speedKmh: Double?, modifier: Modifier) {
    val colors = CivicTheme.colors
    val animate = LocalAnimationsEnabled.current
    val speed by rememberUpdatedState((speedKmh ?: 0.0).toFloat())
    var travelled by remember { mutableFloatStateOf(0f) }
    val moving = animate && (speedKmh ?: 0.0) >= 1.0
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            delay(28)
            val now = withFrameMillis { it }
            // Tope para que a alta velocidad no parezca que va hacia atrás.
            travelled = (travelled + (now - last) / 1000f * (speed * 0.035f).coerceAtMost(3.5f)) % 1f
            last = now
        }
    }
    val light = colors.primary
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Punto donde se juntan las líneas: la prolongación de las llantas de la foto.
        val far = Offset(w * 1.9f, h * -0.19f)
        fun at(near: Offset, z: Float) = Offset(far.x + (near.x - far.x) / z, far.y + (near.y - far.y) / z)
        val fade = Brush.horizontalGradient(
            0f to Color.Transparent, 0.3f to light, 0.72f to light, 1f to Color.Transparent, startX = -w * 0.02f, endX = w * 1.28f,
        )
        val outer = Offset(-w * 0.12f, h * 1.27f)
        val inner = Offset(-w * 0.34f, h * 0.82f)
        for (edge in listOf(outer, inner)) {
            drawLine(fade, at(edge, 0.95f), at(edge, 3.2f), strokeWidth = 14.dp.toPx(), alpha = 0.10f)
            drawLine(fade, at(edge, 0.95f), at(edge, 3.2f), strokeWidth = 2.dp.toPx(), alpha = 0.75f)
        }
        // Travesaños que pasan bajo el auto, más juntos a lo lejos.
        for (i in 0 until 9) {
            val z = 0.95f + (i + travelled) * 0.25f
            drawLine(fade, at(outer, z), at(inner, z), strokeWidth = 5.dp.toPx() / z, alpha = 0.34f / z)
        }
    }
}

/**
 * Foto del Civic con efectos ligeros: un barrido de luz lo dibuja al abrir la app, faros y calaveras
 * que se encienden con un destello al arrancar el motor y un brillo que
 * recorre la carrocería cada pocos segundos. Las posiciones de las luces son
 * fracciones de la imagen civic_hero (900 × 575, auto mirando a la izquierda).
 */
@Composable
private fun AnimatedCar(engineRunning: Boolean, reveal: Boolean, modifier: Modifier) {
    val animate = LocalAnimationsEnabled.current
    val scan = CivicTheme.colors.primary
    val enter = remember { Animatable(if (reveal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (reveal) {
            delay(250)
            enter.animateTo(1f, tween(1_100, easing = FastOutSlowInEasing))
        }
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
                if (reveal && previous == null) delay(1_200)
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
            delay(2_500)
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
            .aspectRatio(CAR_RATIO)
            .drawWithContent {
                val p = enter.value
                if (p >= 1f) {
                    drawContent()
                } else {
                    // De la defensa a la cajuela: detrás de la línea de luz el auto ya está.
                    val x = size.width * p
                    clipRect(right = x) { this@drawWithContent.drawContent() }
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, scan.copy(alpha = 0.45f)), x - size.width * 0.16f, x),
                        Offset(x - size.width * 0.16f, 0f), Size(size.width * 0.16f, size.height * 0.8f),
                    )
                    drawLine(scan, Offset(x, 0f), Offset(x, size.height * 0.8f), strokeWidth = 3.dp.toPx())
                }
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
