package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.RainbowCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Calendar

class TimeSlotManagerTest {
    private val manager = TimeSlotManager()

    @Test
    fun `07点判定为晨间时段`() {
        assertEquals(TimeSlot.MORNING, manager.getTimeSlot(7))
    }

    @Test
    fun `17点判定为午后下班时段`() {
        assertEquals(TimeSlot.AFTERNOON, manager.getTimeSlot(17))
    }

    @Test
    fun `22点判定为睡前夜间时段`() {
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(22))
    }

    @Test
    fun `晨间时段边界测试`() {
        assertEquals(TimeSlot.MORNING, manager.getTimeSlot(6))
        assertEquals(TimeSlot.MORNING, manager.getTimeSlot(11))
    }

    @Test
    fun `午后时段边界测试`() {
        assertEquals(TimeSlot.AFTERNOON, manager.getTimeSlot(12))
        assertEquals(TimeSlot.AFTERNOON, manager.getTimeSlot(19))
    }

    @Test
    fun `夜间时段边界测试`() {
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(20))
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(23))
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(0))
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(5))
    }

    @Test
    fun `基于时间戳判定时段测试`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 30)
        }
        assertEquals(TimeSlot.MORNING, manager.getTimeSlot(cal.timeInMillis))

        cal.set(Calendar.HOUR_OF_DAY, 14)
        assertEquals(TimeSlot.AFTERNOON, manager.getTimeSlot(cal.timeInMillis))

        cal.set(Calendar.HOUR_OF_DAY, 21)
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(cal.timeInMillis))
    }

    @Test
    fun `获取当前时段非空测试`() {
        assertNotNull(manager.getCurrentTimeSlot())
    }

    @Test
    fun `领域卡片模型实例化与默认值测试`() {
        val meeting: BriefingCard = MeetingCard(id = "m1", title = "架构会", startTime = 1000L)
        val train: BriefingCard = TrainCard(id = "t1", trainNo = "G1234", depTime = 2000L)
        val flight: BriefingCard = FlightCard(id = "f1", flightNo = "CA1234", depTime = 3000L)
        val weather: BriefingCard = WeatherCard()
        val sleep: BriefingCard = SleepCard()
        val rainbow: BriefingCard = RainbowCard()
        val mijia: BriefingCard = MijiaCard()
        val music: BriefingCard = MusicCard()
        val news: BriefingCard = NewsCard()
        val commute: BriefingCard = CommuteCard()

        assertEquals("m1", meeting.id)
        assertEquals("t1", train.id)
        assertEquals("f1", flight.id)
        assertEquals("weather", weather.id)
        assertEquals("sleep", sleep.id)
        assertEquals("rainbow", rainbow.id)
        assertEquals("mijia", mijia.id)
        assertEquals("music", music.id)
        assertEquals("news", news.id)
        assertEquals("commute", commute.id)
    }
}
