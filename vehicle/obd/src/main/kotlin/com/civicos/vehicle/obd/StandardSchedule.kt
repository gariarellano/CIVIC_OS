package com.civicos.vehicle.obd

/**
 * Decide qué dato común toca pedir en el turno que dejan libre las RPM. No hace E/S: el sondeo le pregunta
 * y le avisa cómo salió. Siempre entrega uno solo, así los datos lentos nunca se juntan.
 */
class StandardSchedule(private val clock: () -> Long, supported: Set<Int>) {

    /** Dato que comparte turno y cada cuánto conviene tenerlo. Con un escáner lento se estiran, menos la velocidad. */
    enum class Item(val pid: StandardPid?, val everyMs: Long) {
        // En este orden se piden al conectar.
        SPEED(StandardPid.VEHICLE_SPEED, 500),
        // De aquí sale el consumo instantáneo.
        AIR_FLOW(StandardPid.MAF_AIR_FLOW, 800),
        THROTTLE(StandardPid.THROTTLE_POSITION, 800),
        LOAD(StandardPid.ENGINE_LOAD, 4_000),
        FUEL(StandardPid.FUEL_LEVEL, 60_000),
        COOLANT(StandardPid.COOLANT_TEMP, 10_000),
        /** Voltaje que mide el escáner en el conector (ATRV). */
        ADAPTER_VOLTAGE(null, 15_000),
        /** Check Engine y cuántos códigos hay (0101). */
        CHECK_ENGINE(null, 30_000),
        MODULE_VOLTAGE(StandardPid.CONTROL_MODULE_VOLTAGE, 30_000),
        DISTANCE(StandardPid.DISTANCE_SINCE_CLEAR, 60_000),
        // Si la ECU no soporta 0146 no se muestra temperatura exterior (nunca se sustituye por la de admisión).
        OUTSIDE_TEMP(StandardPid.AMBIENT_AIR_TEMP, 60_000),
        OIL_TEMP(StandardPid.ENGINE_OIL_TEMP, 30_000),
        INTAKE_TEMP(StandardPid.INTAKE_AIR_TEMP, 60_000),
        MANIFOLD(StandardPid.INTAKE_MANIFOLD_PRESSURE, 30_000),
        SHORT_TRIM(StandardPid.SHORT_TERM_FUEL_TRIM_B1, 60_000),
        LONG_TRIM(StandardPid.LONG_TERM_FUEL_TRIM_B1, 60_000),
    }

    private val items = Item.entries.filter {
        when (it) {
            Item.ADAPTER_VOLTAGE -> true
            Item.CHECK_ENGINE -> 0x01 in supported
            else -> it.pid!!.pidNumber in supported
        }
    }
    private val dueAt = mutableMapOf<Item, Long>()
    private var last: Item? = null

    /**
     * La velocidad si ya le toca y no fue lo último que se pidió: así le quita turno a los demás, pero nunca todos.
     * Si no, el más atrasado en proporción a su frecuencia (a los lentos se les cuenta como si fueran de 4 s, para que la
     * temperatura del motor no se retrase el doble o el triple), o null si todos están al día y el turno es otra vez de las RPM.
     */
    fun next(): Item? {
        val now = clock()
        fun lateness(item: Item): Double = dueAt[item]?.let { (now - it).toDouble() / minOf(item.everyMs, MAX_STRETCH_MS) } ?: NEVER_ASKED
        if (last != Item.SPEED && Item.SPEED in items && lateness(Item.SPEED) >= 0.0) return Item.SPEED
        return items.maxByOrNull(::lateness)?.takeIf { lateness(it) >= 0.0 }
    }

    /**
     * [turnStart]: cuándo empezó el turno, para que la frecuencia no se alargue con lo que tardó la respuesta.
     * [answered] false: se perdió la respuesta; un dato lento no espera su minuto completo para repetirse.
     */
    fun onAsked(item: Item, turnStart: Long, answered: Boolean) {
        last = item
        dueAt[item] = turnStart + if (answered) item.everyMs else minOf(item.everyMs, RETRY_MS)
    }

    companion object {
        private const val RETRY_MS = 5_000L
        /** Al conectar, lo que falta por conocer va antes que repetir lo que ya se sabe. */
        private const val NEVER_ASKED = 5.0
        private const val MAX_STRETCH_MS = 4_000L
    }
}
