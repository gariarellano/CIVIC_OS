package com.civicos.vehicle.obd

/**
 * Ruta para llegar a una computadora Honda con el servicio 0x22 (sólo lectura).
 *
 * - 11 bits: el mismo protocolo del OBD2 normal; se cambia sólo el encabezado.
 * - 29 bits: direccionamiento físico Honda 18 DA [ECU] F1 (F1 = herramienta).
 *   Requiere cambiar el adaptador a ISO 15765-4 29 bits (ATSP7) y regresar al
 *   protocolo original al terminar.
 */
enum class EcuRoute(
    val label: String,
    val shortLabel: String,
    /** Encabezado CAN que se envía (3 hex en 11 bits, 6 hex en 29 bits sin la prioridad). */
    val header: String,
    /** Filtro de recepción en 29 bits (respuesta de la ECU hacia la herramienta). */
    val receiveFilter: String? = null,
) {
    FUNCTIONAL_11("Todas las ECU · 7DF (11 bits)", "7DF", "7DF"),
    PCM_11("Motor · 7E0 (11 bits)", "7E0", "7E0"),
    PCM_29("Motor · DA0E (29 bits)", "DA0E", "DA0EF1", "18DAF10E"),
    TCM_29("Transmisión · DA1D (29 bits)", "DA1D", "DA1DF1", "18DAF11D"),
    ;

    val is29Bit: Boolean get() = receiveFilter != null

    /** Encabezado con la prioridad incluida (8 hex), la forma que funcionó en la laptop. */
    val fullHeader: String get() = if (is29Bit) "18$header" else header

    /** Comandos AT para dirigir la siguiente consulta por esta ruta (sólo 29 bits). */
    val setupCommands: List<String>
        get() = if (!is29Bit) emptyList() else listOf("ATSP7", "ATCP18", "ATSH$header", "ATCRA$receiveFilter", "ATH1")

    /**
     * Ajustes que ayudan a que llegue la respuesta completa, pero que algunos
     * clones no conocen; si contestan "?" se sigue igual.
     * - Control de flujo propio hacia 18 DA [ECU] F1 con 20 ms entre tramas, para
     *   que un escáner lento no pierda tramas de las respuestas largas (54 bytes).
     * - Más tiempo de espera entre tramas (ATST96 ≈ 600 ms).
     */
    val optionalSetupCommands: List<String>
        get() = if (!is29Bit) emptyList() else listOf("ATFCSH18$header", "ATFCSD300014", "ATFCSM1", "ATST96")
}

/** Qué tan seguro es que una señal exista y signifique lo que dice. */
enum class Evidence(val label: String, val description: String) {
    OBSERVED(
        "Responde en tu Civic",
        "Tu auto ya contestó a esta consulta. Falta comparar con el tablero para confirmar el significado.",
    ),
    MODEL_YEAR_SUPPORTED(
        "Documentado 2012–2013",
        "OBDb tiene escaneos reales de Civic 2012 y 2013 con esta respuesta (54 bytes). " +
            "Ningún número se usa hasta confirmarlo con el tablero.",
    ),
    UNDECODED(
        "Sin descifrar",
        "La consulta existe para tu modelo pero aún no se sabe qué significa cada byte. Se muestran los datos crudos.",
    ),
    EXPERIMENTAL(
        "Experimental",
        "Documentada en otras generaciones del Civic. Puede no existir en el 2013.",
    ),
}

/**
 * Señal dentro de la respuesta de un identificador. Los bits se cuentan desde
 * el primer byte de datos (después de 62 + identificador), empezando por el
 * bit más significativo, como en OBDb (`bix`/`len`). Valor = crudo × mul ÷ div + add.
 */
data class BitSignal(
    val id: String,
    val label: String,
    val unit: String,
    val startBit: Int,
    val lengthBits: Int,
    val mul: Double = 1.0,
    val div: Double = 1.0,
    val add: Double = 0.0,
    val decimals: Int = 0,
    /** Rango razonable; fuera de él el valor se marca como dudoso. */
    val plausible: ClosedFloatingPointRange<Double>? = null,
    val note: String? = null,
) {
    val firstByte: Int get() = startBit / 8
    val lastByte: Int get() = (startBit + lengthBits - 1) / 8

    /** Entero sin signo big-endian, o null si la respuesta es demasiado corta. */
    fun raw(data: IntArray): Long? {
        if (lengthBits <= 0 || lengthBits > 32 || lastByte >= data.size) return null
        var value = 0L
        for (bit in startBit until startBit + lengthBits) {
            val b = (data[bit / 8] shr (7 - bit % 8)) and 1
            value = (value shl 1) or b.toLong()
        }
        return value
    }

    /** Igual, pero de una respuesta a la que le faltan partes: null si no llegó justo la de esta señal. */
    fun decode(m: IsoTpFrames.SparseMessage): Double? {
        if ((firstByte..lastByte).any { m.byteAt(it + 3) == null }) return null
        return decode(IntArray(lastByte + 1) { m.byteAt(it + 3) ?: 0 })
    }

    fun decode(data: IntArray): Double? = raw(data)?.let { it * mul / div + add }

    fun isPlausible(value: Double): Boolean = plausible?.contains(value) ?: true
}

/** Identificador Honda (servicio 0x22) con sus señales conocidas. */
data class HondaDid(
    val did: Int,
    val title: String,
    val description: String,
    /** Rutas a intentar en orden; la primera que responda se recuerda. */
    val routes: List<EcuRoute>,
    val evidence: Evidence,
    val signals: List<BitSignal> = emptyList(),
) {
    val command: String get() = "22" + did.toString(16).uppercase().padStart(4, '0')
    val hexId: String get() = did.toString(16).uppercase().padStart(4, '0')

    /** Bytes de datos que necesita la definición para leer todas sus señales. */
    val bytesNeeded: Int get() = signals.maxOfOrNull { (it.startBit + it.lengthBits + 7) / 8 } ?: 0
}

/**
 * Catálogo de datos Honda para el Civic 2013 (R18Z1, automático de 5).
 * Las definiciones documentadas son una adaptación de OBDb Honda-Civic
 * (CC BY-SA 4.0): nombres traducidos y validaciones añadidas. Ninguna se
 * considera confirmada hasta compararla con el tablero.
 */
object HondaSignalCatalog {
    const val ATTRIBUTION =
        "Definiciones adaptadas de OBDb Honda-Civic (github.com/OBDb/Honda-Civic), licencia CC BY-SA 4.0. " +
            "Nombres traducidos y validaciones añadidas por Civic OS."

    private val PCM_ROUTES = listOf(EcuRoute.PCM_11, EcuRoute.PCM_29)

    val ODOMETER_RUNTIME = HondaDid(
        0x2660, "Odómetro y tiempo de motor",
        "Kilometraje total guardado en la computadora del motor y segundos desde el arranque.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(
            BitSignal("odometer", "Odómetro", "km", 344, 24, plausible = 0.0..999_999.0,
                note = "Compáralo con el tablero (km o millas)."),
            BitSignal("runtime", "Tiempo desde el arranque", "s", 368, 16, plausible = 0.0..65_535.0),
        ),
    )

    val ALTERNATOR = HondaDid(
        0x2610, "Alternador",
        "Qué tanto está trabajando el alternador. No es corriente en amperes ni salud de la batería.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(
            BitSignal("generator", "Actividad del alternador", "%", 184, 8, mul = 100.0, div = 255.0, plausible = 0.0..100.0),
            BitSignal("ac_clutch", "Clutch del A/C (1 = pegado)", "", 262, 1, plausible = 0.0..1.0),
        ),
    )

    val AIR_FUEL = HondaDid(
        0x2611, "Mezcla aire/gasolina",
        "Relación aire/gasolina medida. No es lambda directamente.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(BitSignal("afr", "Relación aire/gasolina", ":1", 64, 16, mul = 29.4, div = 65_535.0, decimals = 2, plausible = 5.0..29.4)),
    )

    val COMMANDED_RATIO = HondaDid(
        0x2661, "Mezcla pedida por la computadora",
        "Relación que la computadora quiere lograr (0 a 29.4). Se confirma su significado antes de usarla.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(BitSignal("commanded_ratio", "Relación comandada", ":1", 64, 16, div = 2_229.081633, decimals = 2, plausible = 0.0..29.4)),
    )

    val KNOCK = HondaDid(
        0x2662, "Control de detonación",
        "Índice de cuánto corrige la computadora por cascabeleo. Sin unidad: no son grados.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(
            BitSignal("knock", "Índice de detonación", "", 80, 8, mul = 2.0, div = 255.0, decimals = 2, plausible = 0.0..2.0),
            BitSignal("vtc_duty", "Trabajo del VTC (árbol de levas)", "%", 224, 8, mul = 100.0, div = 255.0, plausible = 0.0..100.0),
        ),
    )

    val GEAR = HondaDid(
        0x2612, "Marcha actual",
        "Documentada en otros Civic, pero en el tuyo no cambió. La palanca se lee en el bloque 2221.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(
            BitSignal("gear_v2", "Marcha (variante 2, byte 44)", "", 352, 8, plausible = 0.0..255.0),
            BitSignal("gear_v3", "Marcha (variante 3, byte 46)", "", 368, 8, plausible = 0.0..255.0),
        ),
    )

    val MISFIRES = HondaDid(
        0x2663, "Fallas de encendido por cilindro",
        "Contadores de fallas de encendido de cada cilindro. Las dos variantes miden cosas distintas: no se suman.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        (1..4).map { c -> BitSignal("mis_$c", "Cilindro $c", "", 272 + 16 * (c - 1), 16, plausible = 0.0..65_535.0) } +
            (1..4).map { c -> BitSignal("mis_cnt3_$c", "Cilindro $c (variante 3)", "", 160 + 16 * (c - 1), 16, plausible = 0.0..65_535.0) },
    )

    val MISFIRES_ALT = HondaDid(
        0x266C, "Fallas de encendido (variante 1)",
        "Otra ventana de conteo de fallas de encendido por cilindro.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        (1..4).map { c -> BitSignal("mis_cnt1_$c", "Cilindro $c", "", 48 + 8 * (c - 1), 8, plausible = 0.0..255.0) },
    )

    val AC_PRESSURE = HondaDid(
        0x2613, "Presión del A/C",
        "Presión del gas del aire acondicionado que mide la computadora del motor.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(BitSignal("ac_pressure", "Presión del A/C", "kPa", 120, 16, plausible = 0.0..4_000.0)),
    )
    val AIR_FUEL_MIX = HondaDid(
        0x266D, "Mezcla aire/gasolina (%)",
        "Otra lectura de la mezcla, en porcentaje. Se confirma su significado antes de usarla.",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(BitSignal("air_fuel_mix", "Mezcla", "%", 72, 8, div = 2.0, decimals = 1, plausible = 0.0..127.0)),
    )
    val BATTERY_DISTANCE = HondaDid(
        0x2240, "Distancia desde cambio de batería",
        "Kilómetros desde que se desconectó o cambió la batería (65,535 suele significar \"sin dato\").",
        PCM_ROUTES, Evidence.MODEL_YEAR_SUPPORTED,
        listOf(BitSignal("battery_distance", "Distancia", "km", 80, 32, plausible = 0.0..250_000.0)),
    )

    val OBSERVED_2241 = HondaDid(
        0x2241, "Bloque 2241", "Tu Civic ya respondió 01 00 00. Se vigila con la prueba de la palanca.",
        listOf(EcuRoute.FUNCTIONAL_11), Evidence.OBSERVED,
    )
    val OBSERVED_2242 = HondaDid(
        0x2242, "Bloque 2242", "Tu Civic ya respondió 00 00 00. Se vigila con la prueba de la palanca.",
        listOf(EcuRoute.FUNCTIONAL_11), Evidence.OBSERVED,
    )

    /** Lo contesta la computadora del motor (0E); la dirección 1D no responde en este auto. */
    val TRANSMISSION_TEMP = HondaDid(
        0x2201, "Temperatura de la transmisión",
        "Temperatura del aceite de la transmisión. En tu Civic subió de 30 a 54 °C al calentarse; " +
            "falta compararla con otro medidor.",
        listOf(EcuRoute.PCM_29), Evidence.OBSERVED,
        listOf(BitSignal("atf", "Aceite de la transmisión", "°C", 208, 8, add = -40.0, plausible = -40.0..160.0)),
    )
    val LEVER_BRAKE = HondaDid(
        0x2221, "Palanca y freno",
        "Posición de la palanca y pedal del freno. Probado en tu Civic con la llave en ON.",
        listOf(EcuRoute.PCM_29), Evidence.OBSERVED,
        listOf(
            BitSignal("lever_main", "Palanca P/R/N/D (crudo)", "", 104, 8),
            BitSignal("lever_low", "Palanca D3/2/1 (crudo)", "", 120, 8),
            BitSignal("brake", "Freno pisado", "", 201, 1),
        ),
    )

    /** En el orden en que se recomienda validarlos. */
    val all: List<HondaDid> = listOf(
        ODOMETER_RUNTIME, ALTERNATOR, AIR_FUEL, COMMANDED_RATIO, KNOCK, MISFIRES, MISFIRES_ALT, GEAR,
        AC_PRESSURE, AIR_FUEL_MIX, BATTERY_DISTANCE, OBSERVED_2241, OBSERVED_2242, TRANSMISSION_TEMP, LEVER_BRAKE,
    )

    fun byDid(did: Int): HondaDid? = all.firstOrNull { it.did == did }
}

/** Estadísticas de una prueba de velocidad del adaptador. */
data class BenchmarkResult(
    val durationMs: Long,
    val requests: Int,
    val valid: Int,
    val noData: Int,
    val errors: Int,
    val timeouts: Int,
    val latencyP50Ms: Long?,
    val latencyP95Ms: Long?,
) {
    /** Respuestas válidas por segundo. */
    val validPerSecond: Double get() = if (durationMs <= 0) 0.0 else valid * 1000.0 / durationMs
    val errorRatePercent: Double get() = if (requests == 0) 0.0 else (requests - valid) * 100.0 / requests

    companion object {
        fun from(durationMs: Long, latenciesOfValid: List<Long>, requests: Int, noData: Int, errors: Int, timeouts: Int): BenchmarkResult {
            val sorted = latenciesOfValid.sorted()
            fun pct(p: Double): Long? = if (sorted.isEmpty()) null else sorted[((sorted.size - 1) * p).toInt()]
            return BenchmarkResult(durationMs, requests, sorted.size, noData, errors, timeouts, pct(0.5), pct(0.95))
        }
    }
}

/** Nombres en español de los PIDs SAE del modo 01 para el inventario. */
object SaePidNames {
    private val names = mapOf(
        0x01 to "Check Engine y monitores", 0x03 to "Estado del control de combustible", 0x04 to "Carga calculada",
        0x05 to "Temperatura del refrigerante", 0x06 to "Ajuste corto de combustible", 0x07 to "Ajuste largo de combustible",
        0x0B to "Presión del múltiple (MAP)", 0x0C to "RPM", 0x0D to "Velocidad", 0x0E to "Avance de encendido",
        0x0F to "Temperatura de admisión", 0x10 to "Flujo de aire (MAF)", 0x11 to "Posición del acelerador",
        0x13 to "Sensores de oxígeno presentes", 0x14 to "Sensor O2 1", 0x15 to "Sensor O2 2",
        0x1C to "Norma OBD", 0x1F to "Tiempo desde el arranque", 0x21 to "Distancia con Check Engine",
        0x24 to "Sensor O2 banda ancha (voltaje)", 0x2E to "Purga EVAP", 0x2F to "Nivel de gasolina",
        0x30 to "Calentamientos desde borrado", 0x31 to "Distancia desde borrado", 0x33 to "Presión barométrica",
        0x34 to "Sensor O2 banda ancha (corriente)", 0x3C to "Temperatura del catalizador",
        0x41 to "Monitores de este ciclo", 0x42 to "Voltaje del módulo", 0x43 to "Carga absoluta",
        0x44 to "Mezcla comandada", 0x45 to "Acelerador relativo", 0x46 to "Temperatura exterior",
        0x47 to "Acelerador B", 0x49 to "Pedal D", 0x4A to "Pedal E", 0x4C to "Mariposa comandada",
        0x4D to "Tiempo con Check Engine", 0x4E to "Tiempo desde borrado", 0x51 to "Tipo de combustible",
        0x5A to "Pedal relativo", 0x5C to "Temperatura del aceite", 0x5E to "Consumo de gasolina",
        0xA6 to "Odómetro",
    )

    fun name(pid: Int): String = names[pid] ?: if (pid % 0x20 == 0) "Mapa de PIDs soportados" else "PID 01 " + hex(pid)

    fun hex(pid: Int): String = pid.toString(16).uppercase().padStart(2, '0')
}
