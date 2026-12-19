package io.github.ericfl1998.hyperbrief.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import io.github.ericfl1998.hyperbrief.data.source.PreRenderCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences
import io.github.ericfl1998.hyperbrief.data.source.BriefingRepository
import io.github.ericfl1998.hyperbrief.data.source.RecommendationFeedbackStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BriefingUiState(
    val isLoading: Boolean = false,
    val timeSlot: TimeSlot = TimeSlot.MORNING,
    val cards: List<BriefingCard> = emptyList(),
    val speechText: String = "",
    val cardVisibility: Map<String, Boolean> = emptyMap(),
    val voiceMuted: Boolean = false
)

/**
 * 使用 @JvmOverloads：默认的 ViewModel 工厂只认 `(Application)` 构造器，
 * 缺了它会在 Activity 启动时抛 `Cannot create an instance of class BriefingViewModel`。
 */
class BriefingViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: BriefingRepository = BriefingRepository(application),
    private val preferences: BriefingPreferences = BriefingPreferences(application)
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<BriefingUiState> = _uiState.asStateFlow()

    /** 缓存里的全量卡片，开关切换时只在本地过滤，不再回读缓存。 */
    private var allCards: List<BriefingCard> = _uiState.value.cards

    private val cachePrefs = application.getSharedPreferences(PreRenderCache.PREFS_NAME, Context.MODE_PRIVATE)
    @Volatile
    private var foreground = false

    private val cacheListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PreRenderCache.KEY_CACHE_JSON && !foreground) {
            viewModelScope.launch {
                val cached = repository.getCachedBriefing()
                val visibility = loadVisibility()
                allCards = cached.cards
                _uiState.value = _uiState.value.copy(
                    timeSlot = cached.timeSlot,
                    cards = filterVisibleCards(cached.cards, visibility),
                    speechText = cached.speechText,
                    cardVisibility = visibility
                )
            }
        }
    }

    private var lastRefreshAt = 0L
    private var lastRefreshSettings = ""

    init {
        cachePrefs.registerOnSharedPreferenceChangeListener(cacheListener)
    }

    /** 页面在前台时保持当前展示内容不变，避免后台刷新或重新进入时突然跳变。 */
    fun setScreenForeground(value: Boolean) {
        foreground = value
    }

    override fun onCleared() {
        cachePrefs.unregisterOnSharedPreferenceChangeListener(cacheListener)
        super.onCleared()
    }

    private fun loadInitialState(): BriefingUiState {
        val cached = repository.getCachedBriefing()
        val visibility = loadVisibility()
        allCards = cached.cards
        return BriefingUiState(
            isLoading = false,
            timeSlot = cached.timeSlot,
            cards = filterVisibleCards(cached.cards, visibility),
            speechText = cached.speechText,
            cardVisibility = visibility,
            voiceMuted = preferences.voiceMuted
        )
    }

    private fun loadVisibility(): Map<String, Boolean> {
        return mapOf(
            BriefingPreferences.CARD_RINGS to preferences.isCardVisible(BriefingPreferences.CARD_RINGS),
            BriefingPreferences.CARD_SLEEP to preferences.isCardVisible(BriefingPreferences.CARD_SLEEP),
            BriefingPreferences.CARD_WEATHER to preferences.isCardVisible(BriefingPreferences.CARD_WEATHER),
            BriefingPreferences.CARD_COMMUTE to preferences.isCardVisible(BriefingPreferences.CARD_COMMUTE),
            BriefingPreferences.CARD_TRAVEL to preferences.isCardVisible(BriefingPreferences.CARD_TRAVEL),
            BriefingPreferences.CARD_MIJIA to preferences.isCardVisible(BriefingPreferences.CARD_MIJIA),
            BriefingPreferences.CARD_MUSIC to preferences.isCardVisible(BriefingPreferences.CARD_MUSIC),
            BriefingPreferences.CARD_NEWS to preferences.isCardVisible(BriefingPreferences.CARD_NEWS),
            BriefingPreferences.CARD_EXPRESS to preferences.isCardVisible(BriefingPreferences.CARD_EXPRESS),
            BriefingPreferences.CARD_DESTINATION_WEATHER to preferences.isCardVisible(BriefingPreferences.CARD_DESTINATION_WEATHER),
            BriefingPreferences.CARD_CAR to preferences.isCardVisible(BriefingPreferences.CARD_CAR)
        )
    }

    private fun filterVisibleCards(cards: List<BriefingCard>, visibility: Map<String, Boolean>): List<BriefingCard> {
        return cards.filter { card ->
            when (card) {
                is RainbowCard -> card.provider == preferences.healthProvider && visibility[BriefingPreferences.CARD_RINGS] != false
                is SleepCard -> card.provider == preferences.healthProvider && visibility[BriefingPreferences.CARD_SLEEP] != false
                is WeatherCard -> visibility[BriefingPreferences.CARD_WEATHER] != false
                is WeatherAlertCard -> card.alerts.isNotEmpty()
                is CommuteCard -> card.targetId.isNotBlank() || visibility[BriefingPreferences.CARD_COMMUTE] != false
                is TrainCard, is FlightCard -> visibility[BriefingPreferences.CARD_TRAVEL] != false
                is DestinationWeatherCard -> visibility[BriefingPreferences.CARD_DESTINATION_WEATHER] != false
                is MijiaCard -> visibility[BriefingPreferences.CARD_MIJIA] != false
                is MijiaAbnormalCard -> card.alerts.isNotEmpty()
                is MusicCard -> card.data.provider == preferences.musicProvider && visibility[BriefingPreferences.CARD_MUSIC] != false
                is NewsCard -> visibility[BriefingPreferences.CARD_NEWS] != false
                is ExpressCard -> visibility[BriefingPreferences.CARD_EXPRESS] != false
                is CarCard -> card.data.hasData && card.provider in preferences.carProviders &&
                    visibility[BriefingPreferences.CARD_CAR] != false
                is MeetingCard -> true
            }
        }
    }

    fun refresh() = refresh(force = false)

    fun forceRefresh() = refresh(force = true)

    private fun refresh(force: Boolean) {
        val now = System.currentTimeMillis()
        val feedbackRevision = RecommendationFeedbackStore(getApplication<Application>()).revision()
        val settings = "${preferences.healthProvider.key}:${preferences.musicProvider.key}:${preferences.localModelEnabled}:${preferences.localModelBackend.api}:${loadVisibility()}:$feedbackRevision"
        if (_uiState.value.isLoading) return
        if (!force && settings == lastRefreshSettings && now - lastRefreshAt in 0 until 15 * 60_000L) return
        lastRefreshAt = now
        lastRefreshSettings = settings
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                cards = filterVisibleCards(allCards, loadVisibility())
            )
            val updated = repository.refreshBriefing(notify = false)
            val visibility = loadVisibility()
            allCards = updated.cards
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                timeSlot = updated.timeSlot,
                cards = filterVisibleCards(updated.cards, visibility),
                speechText = updated.speechText,
                cardVisibility = visibility
            )
        }
    }

    fun toggleCardVisibility(cardType: String, visible: Boolean) {
        preferences.setCardVisible(cardType, visible)
        val visibility = loadVisibility()
        _uiState.value = _uiState.value.copy(
            cardVisibility = visibility,
            cards = filterVisibleCards(allCards, visibility)
        )
    }

    fun setVoiceMuted(muted: Boolean) {
        preferences.voiceMuted = muted
        _uiState.value = _uiState.value.copy(voiceMuted = muted)
    }

    fun voice(): String = preferences.voice
}
