package com.xiaomi.nowbrief.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.data.source.BriefingPreferences
import com.xiaomi.nowbrief.data.source.BriefingRepository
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
    val isSampleData: Boolean = false,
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

    init {
        refresh()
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
            isSampleData = cached.isSampleData,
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
            BriefingPreferences.CARD_NEWS to preferences.isCardVisible(BriefingPreferences.CARD_NEWS)
        )
    }

    private fun filterVisibleCards(cards: List<BriefingCard>, visibility: Map<String, Boolean>): List<BriefingCard> {
        return cards.filter { card ->
            when (card) {
                is RainbowCard -> visibility[BriefingPreferences.CARD_RINGS] != false
                is SleepCard -> visibility[BriefingPreferences.CARD_SLEEP] != false
                is WeatherCard -> visibility[BriefingPreferences.CARD_WEATHER] != false
                is CommuteCard -> visibility[BriefingPreferences.CARD_COMMUTE] != false
                is TrainCard, is FlightCard -> visibility[BriefingPreferences.CARD_TRAVEL] != false
                is MijiaCard -> visibility[BriefingPreferences.CARD_MIJIA] != false
                is MusicCard -> visibility[BriefingPreferences.CARD_MUSIC] != false
                is NewsCard -> visibility[BriefingPreferences.CARD_NEWS] != false
                is MeetingCard -> true
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val updated = repository.refreshBriefing()
            val visibility = loadVisibility()
            allCards = updated.cards
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                timeSlot = updated.timeSlot,
                cards = filterVisibleCards(updated.cards, visibility),
                speechText = updated.speechText,
                cardVisibility = visibility,
                isSampleData = updated.isSampleData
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
