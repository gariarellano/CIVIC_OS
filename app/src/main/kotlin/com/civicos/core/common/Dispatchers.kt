package com.civicos.core.common

import javax.inject.Qualifier

/** Alcance de corrutinas ligado a la vida de la aplicación. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
