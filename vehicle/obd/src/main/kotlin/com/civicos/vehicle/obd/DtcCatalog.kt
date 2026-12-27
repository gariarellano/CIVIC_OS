package com.civicos.vehicle.obd

import com.civicos.core.model.DtcPriority

/**
 * Descripción de un código de falla en español.
 *
 * @property explanation qué significa en palabras simples.
 * @property hondaSpecific código propio de Honda (P1xxx) en lugar de uno genérico SAE.
 * @property fromCatalog false si no hay descripción exacta y sólo se conoce el grupo del código.
 */
data class DtcInfo(
    val code: String,
    val description: String,
    val possibleCauses: List<String>,
    val priority: DtcPriority,
    val recommendation: String,
    val explanation: String = "",
    val hondaSpecific: Boolean = false,
    val fromCatalog: Boolean = true,
)

/**
 * Base local (sin internet) de códigos genéricos SAE J2012 y algunos códigos
 * propios de Honda. Las descripciones son orientativas: un código indica dónde
 * buscar, no confirma la falla.
 */
object DtcCatalog {
    const val DISCLAIMER =
        "Un código de falla indica el sistema afectado, no confirma la causa. " +
            "Se recomienda una revisión con un técnico antes de reemplazar piezas."

    private fun d(
        code: String, description: String, explanation: String, causes: List<String>,
        priority: DtcPriority, recommendation: String, honda: Boolean = false,
    ) = DtcInfo(code, description, causes, priority, recommendation, explanation, honda)

    private val entries: Map<String, DtcInfo> = listOf(
        d("P0010", "Circuito del actuador de la sincronización variable (VTC), banco 1", "La computadora no logra controlar la válvula que adelanta o atrasa el árbol de levas.", listOf("Solenoide VTC", "Cableado o conector", "Aceite sucio o nivel bajo"), DtcPriority.MEDIUM, "Revisar nivel y estado del aceite y el conector del solenoide VTC."),
        d("P0011", "Sincronización del árbol de levas demasiado adelantada, banco 1", "El árbol de levas no está en la posición que pide la computadora.", listOf("Aceite sucio o de viscosidad incorrecta", "Solenoide VTC", "Actuador VTC", "Cadena de distribución estirada"), DtcPriority.MEDIUM, "Cambiar aceite con la viscosidad correcta (0W-20) y revisar el solenoide VTC."),
        d("P0012", "Sincronización del árbol de levas demasiado atrasada, banco 1", "El árbol de levas se queda atrasado respecto a lo que pide la computadora.", listOf("Aceite sucio", "Solenoide VTC", "Actuador VTC", "Cadena de distribución"), DtcPriority.MEDIUM, "Revisar aceite y el sistema VTC; si persiste, revisar la cadena."),
        d("P0016", "Correlación cigüeñal / árbol de levas", "Las señales del cigüeñal y del árbol de levas no coinciden en el tiempo esperado.", listOf("Cadena de distribución estirada o brincada", "Sensor CKP o CMP", "Actuador VTC"), DtcPriority.HIGH, "Revisar pronto: una cadena brincada puede causar daño al motor."),
        d("P0101", "Rango/rendimiento del circuito del sensor MAF", "El sensor que mide el aire que entra al motor da lecturas que no cuadran con las demás.", listOf("Sensor MAF sucio", "Fuga de vacío", "Filtro de aire obstruido"), DtcPriority.MEDIUM, "Inspeccionar filtro de aire, ductos de admisión y limpiar el sensor MAF."),
        d("P0102", "Circuito del sensor MAF con señal baja", "La señal del sensor de flujo de aire es demasiado baja o no llega.", listOf("Conector suelto", "Cableado dañado", "Sensor MAF"), DtcPriority.MEDIUM, "Revisar el conector y el cableado del sensor MAF."),
        d("P0103", "Circuito del sensor MAF con señal alta", "La señal del sensor de flujo de aire es demasiado alta.", listOf("Corto en el cableado", "Sensor MAF"), DtcPriority.MEDIUM, "Revisar cableado y sensor MAF."),
        d("P0106", "Rango/rendimiento del sensor MAP", "El sensor de presión del múltiple de admisión da lecturas fuera de lo esperado.", listOf("Fuga de vacío", "Sensor MAP", "Manguera de vacío"), DtcPriority.MEDIUM, "Buscar fugas de vacío y revisar el sensor MAP."),
        d("P0107", "Circuito del sensor MAP con señal baja", "La señal del sensor de presión del múltiple es demasiado baja.", listOf("Conector", "Cableado", "Sensor MAP"), DtcPriority.MEDIUM, "Revisar conector y cableado del sensor MAP."),
        d("P0108", "Circuito del sensor MAP con señal alta", "La señal del sensor de presión del múltiple es demasiado alta.", listOf("Cableado", "Sensor MAP", "Fuga de vacío grande"), DtcPriority.MEDIUM, "Revisar sensor MAP y mangueras."),
        d("P0112", "Sensor de temperatura del aire de admisión con señal baja", "El sensor de temperatura del aire marca un valor imposible (como si hiciera muchísimo calor).", listOf("Corto en el cableado", "Sensor IAT"), DtcPriority.LOW, "Revisar el sensor IAT (suele venir integrado en el MAF)."),
        d("P0113", "Sensor de temperatura del aire de admisión con señal alta", "El sensor de temperatura del aire marca un valor imposible (como si hiciera muchísimo frío) o está desconectado.", listOf("Conector suelto", "Cable abierto", "Sensor IAT"), DtcPriority.LOW, "Revisar que el conector del MAF/IAT esté bien puesto."),
        d("P0116", "Rango/rendimiento del sensor de temperatura del refrigerante", "La temperatura del motor que reporta el sensor no cambia como debería.", listOf("Sensor ECT", "Termostato", "Nivel de refrigerante"), DtcPriority.MEDIUM, "Revisar nivel de refrigerante, termostato y sensor ECT."),
        d("P0117", "Sensor de temperatura del refrigerante con señal baja", "El sensor de temperatura del motor marca un valor imposible (muy caliente).", listOf("Corto en el cableado", "Sensor ECT"), DtcPriority.MEDIUM, "Revisar el sensor ECT; no confíes en el indicador de temperatura hasta repararlo."),
        d("P0118", "Sensor de temperatura del refrigerante con señal alta", "El sensor de temperatura del motor marca un valor imposible (muy frío) o está desconectado.", listOf("Conector suelto", "Cable abierto", "Sensor ECT"), DtcPriority.MEDIUM, "Revisar el sensor ECT; el ventilador puede quedarse encendido siempre."),
        d("P0122", "Sensor de posición del acelerador con señal baja", "La señal que dice cuánto está abierto el cuerpo de aceleración es demasiado baja.", listOf("Cuerpo de aceleración", "Cableado"), DtcPriority.HIGH, "Revisar pronto: el motor puede entrar en modo de emergencia con poca potencia."),
        d("P0123", "Sensor de posición del acelerador con señal alta", "La señal del cuerpo de aceleración es demasiado alta.", listOf("Cuerpo de aceleración", "Cableado"), DtcPriority.HIGH, "Revisar pronto: el motor puede entrar en modo de emergencia."),
        d("P0125", "Temperatura del refrigerante insuficiente para control en lazo cerrado", "El motor tarda demasiado en calentarse.", listOf("Termostato atascado abierto", "Sensor ECT", "Nivel de refrigerante bajo"), DtcPriority.LOW, "Revisar el termostato; el consumo de gasolina puede subir."),
        d("P0128", "Temperatura del refrigerante por debajo de la del termostato", "El motor no llega a su temperatura normal de trabajo.", listOf("Termostato atascado abierto", "Sensor de temperatura del refrigerante", "Nivel de refrigerante bajo"), DtcPriority.MEDIUM, "Revisar nivel de refrigerante y funcionamiento del termostato."),
        d("P0133", "Respuesta lenta del sensor de oxígeno (banco 1, sensor 1)", "El sensor que mide el oxígeno en el escape antes del catalizador reacciona demasiado lento.", listOf("Sensor de oxígeno envejecido", "Fuga en el escape", "Problema de cableado"), DtcPriority.MEDIUM, "Revisar fugas en el escape antes del sensor y el estado del sensor A/F."),
        d("P0134", "Sin actividad del sensor de oxígeno (banco 1, sensor 1)", "El sensor de oxígeno delantero no da señal.", listOf("Sensor A/F", "Calentador del sensor", "Cableado"), DtcPriority.MEDIUM, "Revisar el sensor A/F delantero y su conector."),
        d("P0135", "Circuito del calentador del sensor de oxígeno (banco 1, sensor 1)", "El calentador interno del sensor de oxígeno delantero no funciona.", listOf("Sensor A/F", "Fusible", "Cableado"), DtcPriority.MEDIUM, "Revisar fusible y sensor A/F; normalmente se reemplaza el sensor."),
        d("P0137", "Sensor de oxígeno con voltaje bajo (banco 1, sensor 2)", "El sensor de oxígeno después del catalizador marca siempre \"mezcla pobre\".", listOf("Fuga en el escape", "Sensor de oxígeno trasero", "Cableado"), DtcPriority.LOW, "Revisar fugas en el escape y el sensor trasero."),
        d("P0138", "Sensor de oxígeno con voltaje alto (banco 1, sensor 2)", "El sensor de oxígeno después del catalizador marca siempre \"mezcla rica\".", listOf("Sensor de oxígeno trasero", "Mezcla rica real"), DtcPriority.LOW, "Revisar el sensor trasero y los ajustes de combustible."),
        d("P0139", "Respuesta lenta del sensor de oxígeno (banco 1, sensor 2)", "El sensor de oxígeno trasero reacciona demasiado lento.", listOf("Sensor envejecido", "Fuga en el escape"), DtcPriority.LOW, "Reemplazar el sensor trasero si se confirma."),
        d("P0141", "Circuito del calentador del sensor de oxígeno (banco 1, sensor 2)", "El calentador del sensor de oxígeno trasero no funciona.", listOf("Sensor de oxígeno trasero", "Fusible", "Cableado"), DtcPriority.LOW, "Revisar fusible y sensor trasero."),
        d("P0171", "Mezcla pobre (banco 1)", "Al motor le está entrando más aire o menos gasolina de lo que debería.", listOf("Fuga de vacío", "Sensor MAF sucio", "Presión de combustible baja", "Inyectores obstruidos"), DtcPriority.MEDIUM, "Buscar fugas de vacío y revisar ajustes de combustible."),
        d("P0172", "Mezcla rica (banco 1)", "Al motor le está entrando demasiada gasolina para el aire que recibe.", listOf("Inyector con fuga", "Sensor MAF defectuoso", "Presión de combustible alta"), DtcPriority.MEDIUM, "Revisar inyectores, regulador de presión y sensor MAF."),
        d("P0217", "Sobrecalentamiento del motor", "La computadora detectó que el motor está demasiado caliente.", listOf("Nivel de refrigerante bajo", "Ventilador", "Termostato", "Bomba de agua", "Radiador tapado"), DtcPriority.CRITICAL, "Detente en un lugar seguro y apaga el motor. No abras el radiador en caliente."),
        d("P0300", "Fallo de encendido aleatorio o múltiple", "Uno o varios cilindros no están quemando bien la mezcla; el motor tiembla o jalonea.", listOf("Bujías desgastadas", "Bobinas de encendido", "Fuga de vacío", "Combustible de mala calidad"), DtcPriority.HIGH, "Evitar cargas altas; revisar bujías y bobinas pronto. Si la luz parpadea, no manejes: puede dañar el catalizador."),
        d("P0301", "Fallo de encendido en el cilindro 1", "El cilindro 1 no está quemando bien la mezcla.", listOf("Bujía", "Bobina", "Inyector", "Compresión baja"), DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa."),
        d("P0302", "Fallo de encendido en el cilindro 2", "El cilindro 2 no está quemando bien la mezcla.", listOf("Bujía", "Bobina", "Inyector", "Compresión baja"), DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa."),
        d("P0303", "Fallo de encendido en el cilindro 3", "El cilindro 3 no está quemando bien la mezcla.", listOf("Bujía", "Bobina", "Inyector", "Compresión baja"), DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa."),
        d("P0304", "Fallo de encendido en el cilindro 4", "El cilindro 4 no está quemando bien la mezcla.", listOf("Bujía", "Bobina", "Inyector", "Compresión baja"), DtcPriority.HIGH, "Intercambiar bobina/bujía con otro cilindro para aislar la causa."),
        d("P0325", "Circuito del sensor de detonación", "La computadora no recibe bien la señal del sensor que escucha el \"cascabeleo\".", listOf("Sensor de detonación", "Conector", "Cableado"), DtcPriority.MEDIUM, "Revisar el sensor de detonación y su conector; el motor puede perder potencia."),
        d("P0335", "Circuito del sensor de posición del cigüeñal (CKP)", "No llega bien la señal que dice la posición del cigüeñal.", listOf("Sensor CKP", "Cableado", "Rueda dentada del sensor"), DtcPriority.HIGH, "Revisar pronto: el motor puede apagarse o no arrancar."),
        d("P0339", "Señal intermitente del sensor del cigüeñal (CKP)", "La señal del cigüeñal se pierde a ratos.", listOf("Sensor CKP", "Conector flojo", "Cableado"), DtcPriority.HIGH, "Revisar conector y sensor; puede apagarse el motor."),
        d("P0340", "Circuito del sensor de posición del árbol de levas (CMP)", "No llega bien la señal que dice la posición del árbol de levas.", listOf("Sensor CMP", "Cableado"), DtcPriority.MEDIUM, "Revisar sensor CMP y cableado."),
        d("P0341", "Rango/rendimiento del sensor del árbol de levas (CMP)", "La señal del árbol de levas no tiene la forma esperada.", listOf("Sensor CMP", "Cadena de distribución", "Cableado"), DtcPriority.MEDIUM, "Revisar el sensor y la sincronización."),
        d("P0401", "Flujo insuficiente de recirculación de gases (EGR)", "El sistema que recircula gases de escape no está pasando suficiente gas.", listOf("Válvula EGR", "Conductos tapados con carbón"), DtcPriority.LOW, "Limpiar conductos y revisar válvula EGR, si tu motor la tiene."),
        d("P0420", "Eficiencia del catalizador por debajo del umbral (banco 1)", "El catalizador ya no limpia los gases como debería.", listOf("Catalizador degradado", "Sensor de oxígeno posterior", "Fuga en el escape"), DtcPriority.LOW, "Descartar fugas y sensores antes de cambiar el catalizador."),
        d("P0441", "Flujo incorrecto de purga del sistema EVAP", "El sistema que recupera los vapores de gasolina no purga como debería.", listOf("Válvula de purga", "Mangueras EVAP", "Canister"), DtcPriority.LOW, "Revisar válvula de purga y mangueras."),
        d("P0442", "Fuga pequeña en el sistema EVAP", "Hay una pequeña fuga de vapores de gasolina.", listOf("Tapón de gasolina mal cerrado", "Manguera EVAP", "Válvula de ventilación"), DtcPriority.LOW, "Revisa primero que el tapón de gasolina cierre bien (debe sonar \"clic\")."),
        d("P0443", "Circuito de la válvula de purga EVAP", "La válvula que controla los vapores de gasolina no responde eléctricamente.", listOf("Válvula de purga", "Cableado"), DtcPriority.LOW, "Revisar la válvula de purga y su conector."),
        d("P0446", "Circuito de control de ventilación EVAP", "La válvula de ventilación del canister no funciona bien.", listOf("Válvula de ventilación", "Canister", "Cableado"), DtcPriority.LOW, "Revisar la válvula de ventilación del canister."),
        d("P0451", "Rango/rendimiento del sensor de presión del tanque", "El sensor de presión del tanque de gasolina da lecturas raras.", listOf("Sensor de presión del tanque", "Cableado"), DtcPriority.LOW, "Revisar el sensor del tanque."),
        d("P0455", "Fuga grande en el sistema EVAP", "Hay una fuga grande de vapores de gasolina.", listOf("Tapón de gasolina flojo o faltante", "Manguera EVAP desconectada", "Canister"), DtcPriority.LOW, "Revisa el tapón de gasolina; si persiste, revisar mangueras EVAP."),
        d("P0456", "Fuga muy pequeña en el sistema EVAP", "Hay una fuga muy pequeña de vapores de gasolina.", listOf("Sello del tapón de gasolina", "Manguera EVAP"), DtcPriority.LOW, "Reemplazar el tapón de gasolina suele resolverlo."),
        d("P0457", "Fuga EVAP: tapón de gasolina flojo o faltante", "La computadora sospecha que el tapón de gasolina no está bien cerrado.", listOf("Tapón de gasolina flojo", "Sello del tapón"), DtcPriority.LOW, "Aprieta el tapón hasta que haga clic; el código se apaga solo tras varios viajes."),
        d("P0461", "Rango/rendimiento del sensor de nivel de combustible", "El sensor de nivel de gasolina da lecturas que no cuadran.", listOf("Flotador del tanque", "Cableado"), DtcPriority.LOW, "El indicador de gasolina puede marcar mal: no confíes en él hasta revisarlo."),
        d("P0497", "Flujo bajo de purga del sistema EVAP", "Pasa menos vapor de gasolina del esperado hacia el motor.", listOf("Válvula de purga", "Manguera tapada", "Canister saturado"), DtcPriority.LOW, "Revisar válvula de purga y mangueras."),
        d("P0500", "Sensor de velocidad del vehículo", "La computadora no recibe la velocidad del auto.", listOf("Sensor de velocidad", "Cableado", "Módulo ABS"), DtcPriority.MEDIUM, "Revisar sensor de velocidad; el velocímetro y los cambios pueden fallar."),
        d("P0505", "Sistema de control de ralentí", "El motor no mantiene bien la marcha mínima.", listOf("Cuerpo de aceleración sucio", "Fuga de vacío", "Válvula IAC"), DtcPriority.LOW, "Limpiar el cuerpo de aceleración y revisar fugas de vacío."),
        d("P0506", "Ralentí más bajo de lo esperado", "La marcha mínima está más baja de lo que pide la computadora.", listOf("Cuerpo de aceleración sucio", "Fuga de vacío"), DtcPriority.LOW, "Limpiar el cuerpo de aceleración."),
        d("P0507", "Ralentí más alto de lo esperado", "La marcha mínima está más alta de lo que pide la computadora.", listOf("Fuga de vacío", "Cuerpo de aceleración"), DtcPriority.LOW, "Buscar fugas de vacío."),
        d("P0562", "Voltaje del sistema bajo", "El voltaje eléctrico del auto está más bajo de lo normal.", listOf("Batería débil", "Alternador", "Conexiones de batería sueltas o sulfatadas"), DtcPriority.HIGH, "Probar batería y sistema de carga con un multímetro o probador."),
        d("P0563", "Voltaje del sistema alto", "El voltaje eléctrico del auto está más alto de lo normal.", listOf("Regulador del alternador", "Conexión a tierra deficiente"), DtcPriority.HIGH, "Revisar el sistema de carga: el sobrevoltaje puede dañar módulos."),
        d("P0601", "Error de memoria interna de la computadora (PCM)", "La computadora del motor detectó un error en su propia memoria.", listOf("PCM", "Reprogramación incompleta"), DtcPriority.HIGH, "Requiere taller especializado."),
        d("P0700", "Falla en el sistema de control de la transmisión", "La transmisión reportó una falla; hay otro código de transmisión guardado.", listOf("Ver códigos adicionales de la transmisión"), DtcPriority.HIGH, "Leer los códigos del módulo de transmisión con un escáner compatible."),
        d("P0705", "Circuito del sensor de rango de la transmisión", "La computadora no sabe bien en qué posición está la palanca (P, R, N, D).", listOf("Interruptor de rango", "Cableado", "Ajuste del cable de la palanca"), DtcPriority.HIGH, "Revisar pronto: puede no arrancar o cambiar mal."),
        d("P0711", "Rango/rendimiento del sensor de temperatura del aceite de la transmisión", "El sensor de temperatura del aceite de la transmisión da lecturas raras.", listOf("Sensor", "Cableado", "Aceite de transmisión"), DtcPriority.MEDIUM, "Revisar el sensor y el aceite de la transmisión."),
        d("P0715", "Sensor de velocidad de entrada de la transmisión", "No llega bien la señal de velocidad de entrada de la transmisión.", listOf("Sensor", "Cableado"), DtcPriority.HIGH, "Revisar pronto: los cambios pueden ser bruscos."),
        d("P0720", "Sensor de velocidad de salida de la transmisión", "No llega bien la señal de velocidad de salida de la transmisión.", listOf("Sensor", "Cableado"), DtcPriority.HIGH, "Revisar pronto: los cambios pueden fallar."),
        d("P0730", "Relación de marcha incorrecta", "La transmisión no está en la relación de engranes que debería (puede estar patinando).", listOf("Nivel o estado del aceite de transmisión", "Solenoides", "Desgaste interno"), DtcPriority.HIGH, "Revisar el nivel y estado del aceite ATF (Honda ATF DW-1) y evitar aceleraciones fuertes."),
        d("P0740", "Circuito del embrague del convertidor de par", "El convertidor de par no se acopla como debería.", listOf("Solenoide", "Aceite de transmisión", "Cableado"), DtcPriority.MEDIUM, "Revisar aceite ATF y solenoides; el consumo puede subir."),
        d("P0741", "Embrague del convertidor de par atascado en apagado", "El convertidor de par no se bloquea en carretera.", listOf("Solenoide", "Aceite de transmisión", "Convertidor"), DtcPriority.MEDIUM, "Revisar aceite ATF; el motor revolucionará más en carretera."),
        d("P0780", "Falla en el cambio de velocidad", "La transmisión tuvo un problema al hacer un cambio.", listOf("Aceite de transmisión", "Solenoides", "Desgaste interno"), DtcPriority.HIGH, "Revisar aceite ATF y llevar a un taller de transmisiones."),
        d("P0962", "Solenoide de control de presión A, señal baja", "El solenoide que controla la presión de la transmisión tiene una falla eléctrica.", listOf("Solenoide", "Cableado"), DtcPriority.HIGH, "Revisar en taller; los cambios pueden ser bruscos."),
        d("P0963", "Solenoide de control de presión A, señal alta", "El solenoide que controla la presión de la transmisión tiene una falla eléctrica.", listOf("Solenoide", "Cableado"), DtcPriority.HIGH, "Revisar en taller; los cambios pueden ser bruscos."),
        d("P0973", "Solenoide de cambios A, señal baja", "Un solenoide de cambios de la transmisión tiene una falla eléctrica.", listOf("Solenoide", "Cableado"), DtcPriority.HIGH, "Revisar en taller."),
        d("P0974", "Solenoide de cambios A, señal alta", "Un solenoide de cambios de la transmisión tiene una falla eléctrica.", listOf("Solenoide", "Cableado"), DtcPriority.HIGH, "Revisar en taller."),
        d("P2183", "Rango/rendimiento del sensor 2 de temperatura del refrigerante", "El segundo sensor de temperatura del motor (a la salida del radiador) da lecturas raras.", listOf("Sensor ECT2", "Termostato", "Nivel de refrigerante"), DtcPriority.MEDIUM, "Revisar el sensor ECT2 y el termostato."),
        d("P2185", "Sensor 2 de temperatura del refrigerante con señal alta", "El segundo sensor de temperatura del motor está desconectado o marca muy frío.", listOf("Sensor ECT2", "Cableado"), DtcPriority.MEDIUM, "Revisar conector y sensor ECT2."),
        d("P2195", "Sensor de oxígeno siempre pobre (banco 1, sensor 1)", "El sensor A/F delantero marca mezcla pobre todo el tiempo.", listOf("Sensor A/F", "Fuga de vacío", "Presión de combustible baja"), DtcPriority.MEDIUM, "Buscar fugas de vacío y revisar el sensor A/F."),
        d("P2196", "Sensor de oxígeno siempre rico (banco 1, sensor 1)", "El sensor A/F delantero marca mezcla rica todo el tiempo.", listOf("Sensor A/F", "Inyector con fuga"), DtcPriority.MEDIUM, "Revisar sensor A/F e inyectores."),
        d("P2238", "Circuito del sensor A/F con señal baja (banco 1, sensor 1)", "El sensor de mezcla aire/gasolina delantero tiene una falla eléctrica.", listOf("Sensor A/F", "Cableado"), DtcPriority.MEDIUM, "Revisar el sensor A/F y su conector."),
        d("P2252", "Circuito de referencia del sensor A/F con señal baja", "El sensor de mezcla aire/gasolina delantero tiene una falla eléctrica.", listOf("Sensor A/F", "Cableado"), DtcPriority.MEDIUM, "Revisar el sensor A/F y su conector."),
        d("P2279", "Fuga de aire en la admisión", "La computadora detectó que entra aire sin medir al motor.", listOf("Manguera rota", "Junta del múltiple", "Válvula PCV"), DtcPriority.MEDIUM, "Buscar mangueras rotas o sueltas después del sensor MAF."),
        d("P2413", "Rendimiento del sistema de recirculación de gases (EGR)", "El sistema EGR no funciona como se espera.", listOf("Válvula EGR", "Conductos con carbón"), DtcPriority.LOW, "Limpiar el sistema EGR."),
        d("P2646", "Sistema del balancín (VTEC) atascado en apagado", "El VTEC no se activa: la presión de aceite del sistema no cambia como debería.", listOf("Nivel de aceite bajo", "Aceite sucio", "Interruptor de presión VTEC", "Solenoide VTEC"), DtcPriority.MEDIUM, "Revisar nivel y estado del aceite; después el interruptor de presión y el solenoide VTEC."),
        d("P2647", "Sistema del balancín (VTEC) atascado en encendido", "El VTEC se quedó activado cuando no debería.", listOf("Interruptor de presión VTEC", "Solenoide VTEC", "Aceite sucio"), DtcPriority.MEDIUM, "Revisar el interruptor de presión y el solenoide VTEC."),
        d("P2648", "Circuito del solenoide VTEC con señal baja", "El solenoide que activa el VTEC tiene una falla eléctrica.", listOf("Solenoide VTEC", "Cableado"), DtcPriority.MEDIUM, "Revisar el solenoide VTEC y su conector."),
        d("P2649", "Circuito del solenoide VTEC con señal alta", "El solenoide que activa el VTEC tiene una falla eléctrica.", listOf("Solenoide VTEC", "Cableado"), DtcPriority.MEDIUM, "Revisar el solenoide VTEC y su conector."),
        d("P2A00", "Rango/rendimiento del sensor A/F (banco 1, sensor 1)", "El sensor de mezcla aire/gasolina delantero da lecturas fuera de rango.", listOf("Sensor A/F envejecido", "Fuga en el escape", "Fuga de vacío"), DtcPriority.MEDIUM, "Revisar fugas y considerar reemplazar el sensor A/F."),
        d("P1009", "Mal funcionamiento del avance del VTC", "El sistema de sincronización variable de Honda no logra adelantar el árbol de levas.", listOf("Aceite sucio o bajo", "Solenoide VTC", "Actuador VTC"), DtcPriority.MEDIUM, "Revisar aceite y el solenoide VTC.", honda = true),
        d("P1259", "Mal funcionamiento del sistema VTEC", "El sistema VTEC de Honda reportó una falla.", listOf("Nivel de aceite bajo", "Interruptor de presión VTEC", "Solenoide VTEC"), DtcPriority.MEDIUM, "Revisar nivel de aceite y el sistema VTEC.", honda = true),
        d("P1297", "Circuito del detector de carga eléctrica (ELD) con voltaje bajo", "El sensor que mide el consumo eléctrico (ELD) en la caja de fusibles da una señal baja.", listOf("ELD en la caja de fusibles del motor", "Cableado"), DtcPriority.LOW, "Revisar la caja de fusibles bajo el cofre; afecta la carga variable del alternador.", honda = true),
        d("P1298", "Circuito del detector de carga eléctrica (ELD) con voltaje alto", "El sensor que mide el consumo eléctrico (ELD) da una señal alta.", listOf("ELD en la caja de fusibles del motor", "Cableado"), DtcPriority.LOW, "Revisar la caja de fusibles bajo el cofre.", honda = true),
        d("P1456", "Fuga en el sistema EVAP (lado del tanque)", "Hay una fuga de vapores de gasolina del lado del tanque. Código usado sobre todo en Honda de años anteriores.", listOf("Tapón de gasolina", "Mangueras del tanque", "Válvulas del tanque"), DtcPriority.LOW, "Revisa primero el tapón de gasolina.", honda = true),
        d("P1457", "Fuga en el sistema EVAP (lado del canister)", "Hay una fuga de vapores de gasolina del lado del canister. Código usado sobre todo en Honda de años anteriores.", listOf("Válvula de cierre de ventilación", "Canister", "Mangueras"), DtcPriority.LOW, "Revisar canister y válvula de ventilación.", honda = true),
        d("P1607", "Falla interna de la computadora (PCM)", "La computadora del motor de Honda detectó un problema interno.", listOf("PCM", "Alimentación o tierra del PCM"), DtcPriority.HIGH, "Revisar alimentación y tierras; si persiste, taller especializado.", honda = true),
        d("U0001", "Bus de comunicación CAN de alta velocidad", "Los módulos del auto tienen problemas para comunicarse entre sí.", listOf("Cableado CAN", "Conector", "Módulo con falla"), DtcPriority.HIGH, "Revisar cableado y conectores; si conectaste accesorios al bus, desconéctalos."),
        d("U0100", "Pérdida de comunicación con el ECM/PCM", "Un módulo dejó de recibir mensajes de la computadora del motor.", listOf("Problema de cableado CAN", "Alimentación del módulo", "Módulo defectuoso"), DtcPriority.HIGH, "Revisar alimentación y comunicación del PCM."),
        d("U0121", "Pérdida de comunicación con el módulo ABS", "Un módulo dejó de recibir mensajes del ABS.", listOf("Cableado CAN", "Módulo ABS", "Fusible"), DtcPriority.HIGH, "Revisar fusibles y conector del ABS."),
        d("U0155", "Pérdida de comunicación con el tablero de instrumentos", "Un módulo dejó de recibir mensajes del tablero.", listOf("Cableado CAN", "Tablero", "Fusible"), DtcPriority.MEDIUM, "Revisar fusibles y conectores del tablero."),
        d("B0002", "Bolsa de aire del conductor, segunda etapa del inflador", "El módulo de bolsas de aire detectó un problema eléctrico en el circuito que activa la segunda etapa de la bolsa del volante. La terminación 13 indica circuito abierto. En un choque, esa bolsa podría no inflarse por completo.", listOf("Conector flojo bajo el volante", "Resorte de reloj (cable espiral) dañado", "Inflador de la bolsa del conductor"), DtcPriority.HIGH, "Llévalo a un taller con experiencia en bolsas de aire. No desconectes ni midas el circuito en casa: la bolsa puede activarse. Pregunta también a Honda por llamados a revisión con tu número de serie."),
    ).associateBy { it.code }

    val size: Int get() = entries.size

    fun lookup(code: String): DtcInfo? = entries[code.uppercase()]

    /** Acepta también el formato largo con tipo de falla ("B0002-13"). */
    fun describe(code: String): DtcInfo {
        val base = code.substringBefore('-')
        return lookup(base) ?: fallback(base.uppercase())
    }

    /**
     * Sin descripción exacta: se explica el grupo al que pertenece el código
     * según la norma SAE J2012 (primer carácter y tercer dígito).
     */
    private fun fallback(code: String): DtcInfo {
        val manufacturer = code.length == 5 && (code[1] == '1' || code[1] == '3')
        val group = groupOf(code)
        val description = when {
            manufacturer -> "Código específico del fabricante" + (group?.let { " · $it" } ?: "")
            group != null -> "Código sin descripción exacta · $group"
            else -> "Código sin descripción en la base local"
        }
        return DtcInfo(
            code = code,
            description = description,
            possibleCauses = emptyList(),
            priority = DtcPriority.MEDIUM,
            recommendation = "Consultar el manual de servicio o un técnico con escáner de Honda.",
            explanation = if (group != null) "Pertenece al grupo: $group." else "",
            hondaSpecific = manufacturer && code.startsWith("P1"),
            fromCatalog = false,
        )
    }

    fun groupOf(code: String): String? {
        if (code.length != 5) return null
        return when (code[0]) {
            'P' -> when (code[2]) {
                '0', '1' -> "Medición de aire y combustible"
                '2' -> "Medición de aire y combustible (circuito de inyectores)"
                '3' -> "Encendido y fallas de combustión"
                '4' -> "Controles auxiliares de emisiones"
                '5' -> "Velocidad del vehículo, ralentí y entradas auxiliares"
                '6' -> "Computadora y salidas auxiliares"
                '7', '8', '9' -> "Transmisión"
                'A', 'B', 'C' -> "Sistema híbrido"
                else -> "Tren motriz"
            }
            'U' -> "Red de comunicación entre módulos"
            'B' -> "Carrocería"
            'C' -> "Chasis (frenos, suspensión, dirección)"
            else -> null
        }
    }
}
