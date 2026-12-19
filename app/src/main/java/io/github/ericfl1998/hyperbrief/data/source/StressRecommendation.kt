package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import java.util.Locale

/**
 * 把健康数据里的压力值作为音乐与新闻推荐的调节因子。
 * 压力偏高时优先舒缓放松的音乐和积极轻松的内容，降低紧张、负面题材的排序。
 */
internal object StressRecommendation {
    const val HIGH_THRESHOLD = 60

    private val CALM_MUSIC_KEYWORDS = listOf(
        "轻音乐", "纯音乐", "钢琴", "治愈", "放松", "舒缓", "助眠", "睡眠", "安静", "温暖",
        "温柔", "抒情", "慢歌", "民谣", "自然", "海浪", "雨声", "白噪音", "冥想", "晚安", "好梦",
        "piano", "acoustic", "lofi", "lo-fi", "sleep", "calm", "relax", "soft", "ambient"
    )
    private val INTENSE_MUSIC_KEYWORDS = listOf(
        "摇滚", "重金属", "电音", "舞曲", "说唱", "燃", "热血", "激烈", "战歌", "狂欢", "劲爆",
        "dj", "hardcore", "metal", "edm", "remix", "rock"
    )
    private val POSITIVE_NEWS_KEYWORDS = listOf(
        "科技", "健康", "养生", "生活", "美食", "旅游", "旅行", "文化", "艺术", "科普", "教育",
        "运动", "天气", "风景", "治愈", "暖心", "成功", "突破", "升级", "改善", "便民", "优惠",
        "福利", "节日", "团圆", "新品", "发布", "体验", "推荐", "攻略", "趣闻"
    )
    private val NEGATIVE_NEWS_KEYWORDS = listOf(
        "事故", "灾难", "死亡", "遇难", "伤亡", "冲突", "战争", "袭击", "爆炸", "火灾", "车祸",
        "诈骗", "逮捕", "判刑", "疫情", "感染", "暴跌", "崩盘", "亏损", "裁员", "失业", "恐慌",
        "危机", "投诉", "曝光", "污染", "台风", "地震", "遇害", "犯罪", "纠纷", "争议", "抗议",
        "暴乱", "凶杀", "坠毁", "坠机", "塌方", "决堤"
    )

    fun isHigh(stress: Int?): Boolean = stress != null && stress >= HIGH_THRESHOLD

    fun intensity(stress: Int?): Double {
        if (stress == null) return 0.0
        return ((stress - 30) / 70.0).coerceIn(0.0, 1.0)
    }

    fun musicBonus(song: MusicRecommendData, stress: Int?): Double {
        val weight = intensity(stress)
        if (weight <= 0.0) return 0.0
        val text = listOf(song.songTitle, song.artist, song.tag).joinToString(" ").lowercase(Locale.ROOT)
        val calm = CALM_MUSIC_KEYWORDS.any { text.contains(it) }
        val intense = INTENSE_MUSIC_KEYWORDS.any { text.contains(it) }
        return weight * (if (calm) 0.8 else 0.0) - weight * (if (intense) 0.8 else 0.0)
    }

    fun newsBonus(article: NewsArticle, stress: Int?): Double {
        val weight = intensity(stress)
        if (weight <= 0.0) return 0.0
        val text = article.title.lowercase(Locale.ROOT)
        val positive = POSITIVE_NEWS_KEYWORDS.any { text.contains(it) }
        val negative = NEGATIVE_NEWS_KEYWORDS.any { text.contains(it) }
        return weight * (if (positive) 0.6 else 0.0) - weight * (if (negative) 0.8 else 0.0)
    }

    fun promptLine(stress: Int?): String? {
        if (stress == null) return null
        return if (isHigh(stress)) {
            "- 健康压力：$stress（偏高）。音乐候选优先选择舒缓、治愈、放松、安静类歌曲，避开激烈、亢奋、重金属或电音；新闻候选优先选择轻松、积极、生活/科技/文化类内容，避开事故、灾难、冲突、恐慌等负面题材；speech 可自然推荐放松音乐，但不要编造或直接播报未提供的健康数值。"
        } else {
            "- 健康压力：$stress（正常）。音乐和新闻可按常规偏好与当前时段选择，无需刻意回避高节奏或负面题材。"
        }
    }
}
