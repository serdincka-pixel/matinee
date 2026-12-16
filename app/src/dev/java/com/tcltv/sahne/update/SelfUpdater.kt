package com.tcltv.sahne.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The dev build is installed by hand while developing; it never offers an update of its own. */
object SelfUpdater {
    const val SUPPORTED = false

    val update: StateFlow<SelfUpdate?> = MutableStateFlow<SelfUpdate?>(null).asStateFlow()

    @Suppress("UNUSED_PARAMETER")
    suspend fun checkIfDue(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    suspend fun checkNow(context: Context): Boolean = true

    @Suppress("UNUSED_PARAMETER")
    suspend fun install(context: Context) = Unit
}
