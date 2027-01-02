package io.github.kouseki224.petitdiary.data

import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
object UiStateCache {
    private val scope get() = ServiceLocator.appScope
    private val harvest get() = ServiceLocator.harvest
    private val stats get() = ServiceLocator.stats
    // 只在前台有页面订阅时刷新数据库；回游戏后台后暂停，避免录制期间持续查询/统计
    private val UI_STOP_TIMEOUT_MS = 5_000L

    // 每到一个 06:00 游戏日边界主动发出新的起点，避免页面长期停留时仍沿用旧日统计
    private val gameDayStartFlow: Flow<Long> = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(TimeUtil.gameDayStartTs(now))
            val next = TimeUtil.nextGameDayStartTs(now)
            delay((next - System.currentTimeMillis()).coerceAtLeast(1_000L))
        }
    }.distinctUntilChanged()

    private fun <T> todayFlow(initial: T, query: suspend (Long) -> Flow<T>): StateFlow<T> =
        gameDayStartFlow.flatMapLatest { query(it) }
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), initial)

    val todayKey: StateFlow<String> by lazy {
        gameDayStartFlow.map { TimeUtil.gameDayKey(it) }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), TimeUtil.gameDayTodayKey())
    }
    val pendingCount: StateFlow<Int> by lazy {
        harvest.pendingCount().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), 0)
    }
    val todayCount: StateFlow<Int> by lazy {
        todayFlow(0) { harvest.todayCount(it) }
    }
    val todayByCategory: StateFlow<List<CategoryCount>> by lazy {
        todayFlow(emptyList()) { harvest.todayByCategory(it) }
    }
    val recentToday: StateFlow<List<HarvestEventEntity>> by lazy {
        todayFlow(emptyList()) { harvest.recentConfirmed(it, 8) }
    }
    val lastSession: StateFlow<List<SessionEntity>> by lazy {
        harvest.recentSessions(1).stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }
    val confirmedTotal: StateFlow<Int> by lazy {
        harvest.confirmedTotal().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), 0)
    }
    val historySessions: StateFlow<List<SessionEntity>> by lazy {
        harvest.allSessionsWithConfirmed().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }
    val sessionCategoryCounts: StateFlow<List<SessionCategoryCount>> by lazy {
        harvest.sessionCategoryCounts().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }
    val historySpeciesRows: StateFlow<List<SessionSpeciesRow>> by lazy {
        harvest.sessionSpeciesRows().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }
    val historyProfitSlices: StateFlow<List<HistoryProfitSlice>> by lazy {
        combine(historySpeciesRows, statsTick) { rows, _ -> rows }
            .mapLatest { rows ->
                withContext(Dispatchers.Default) {
                    runCatching { stats.buildHistoryProfitSlices(rows) }.getOrDefault(emptyList())
                }
            }
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }
    val pendingEvents: StateFlow<List<HarvestEventEntity>> by lazy {
        harvest.pendingEvents().stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())
    }

    val bagStats: StateFlow<Map<String, SpeciesBagStat>> by lazy {
        combine(
            ServiceLocator.accounts.activeAccountFlow,
            harvest.eventsVersion,
        ) { _, _ -> }
            .mapLatest { runCatching { harvest.speciesBagStats() }.getOrDefault(emptyMap()) }
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyMap())
    }

    val recordStats: StateFlow<Map<String, Int>> by lazy {
        bagStats
            .map { stats -> stats.mapValues { it.value.total } }
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyMap())
    }
    val overlay: StateFlow<OverlaySnapshot?> by lazy {
        combine(
            ServiceLocator.accounts.activeAccountFlow,
            harvest.eventsVersion,
            pendingCount,
        ) { _, _, _ -> }
            .mapLatest { runCatching { stats.overlaySnapshot() }.getOrNull() }
            .stateIn(scope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), null)
    }

    private val statsTick = MutableStateFlow(0)
    @Volatile private var statsConfigKey: String? = null

    private fun currentStatsConfigKey(): String {
        val s = ServiceLocator.settings
        return "${s.soupTier}|${s.starWeights}|${s.soupScope}|${s.radiantSell}"
    }

    fun ensureStatsConfig() {
        val key = currentStatsConfigKey()
        val last = statsConfigKey
        if (last == null) {
            statsConfigKey = key
            return
        }
        if (last != key) {
            statsConfigKey = key
            statsTick.value += 1
        }
    }

    val statsBundle: StateFlow<StatsRepository.StatsBundle?> by lazy {
        combine(
            ServiceLocator.accounts.activeAccountFlow,
            harvest.eventsVersion,
            statsTick,
        ) { _, _, tick -> tick }
            .mapLatest {
                withContext(Dispatchers.Default) {
                    runCatching { stats.summary() }.getOrNull()
                }
            }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)
    }

    fun refreshStats() {
        statsTick.value += 1
    }

    fun warmUp() {
        statsConfigKey = currentStatsConfigKey()
        pendingCount
        todayCount
        todayByCategory
        recentToday
        lastSession
        confirmedTotal
        historySessions
        sessionCategoryCounts
        historySpeciesRows
        historyProfitSlices
        pendingEvents
        recordStats
        bagStats
        overlay
        statsBundle
    }
}
