package com.bespectacledcyborg.remoteexplorer.ui.components

import kotlin.time.Duration
import kotlin.time.Clock
import kotlinx.datetime.todayIn
import kotlinx.datetime.plus
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

@Composable
fun rememberToday(zone: TimeZone): LocalDate {
    var today by remember(zone) { mutableStateOf(Clock.System.todayIn(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            today = Clock.System.todayIn(zone)
            delay(untilNextMidnight(zone).inWholeMilliseconds.coerceAtLeast(1))
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, zone) {
        val rereadOnResume = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) today = Clock.System.todayIn(zone)
        }
        lifecycleOwner.lifecycle.addObserver(rereadOnResume)
        onDispose { lifecycleOwner.lifecycle.removeObserver(rereadOnResume) }
    }
    return today
}

private fun untilNextMidnight(zone: TimeZone): Duration {
    val tomorrow = Clock.System.todayIn(zone).plus(1, DateTimeUnit.DAY)
    return tomorrow.atStartOfDayIn(zone) - Clock.System.now()
}
