package io.github.kouseki224.petitdiary.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.delay

@Composable
fun rememberGameDayKey(): String {
    var key by remember { mutableStateOf(TimeUtil.gameDayTodayKey()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val next = TimeUtil.nextGameDayStartTs(now)
            delay((next - now).coerceAtLeast(1_000L))
            key = TimeUtil.gameDayTodayKey()
        }
    }
    return key
}
