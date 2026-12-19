package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthDbHelperTest {

    @Test
    fun `健康数据库不存在时应返回 null 由上层决定不展示卡片`() {
        val helper = HealthDbHelper(dbPath = "/invalid/path/fitness.db")
        assertNull("读不到健康数据时必须返回 null，而不是虚构数字", helper.readLatestSleep())
        assertNull("读不到运动数据时必须返回 null", helper.readTodayActivityRings())
        assertNull("读不到醒来时间时必须返回 null", helper.readLatestWakeTime())
        assertNull("读不到压力数据时必须返回 null", helper.readLatestStress())
    }

    @Test
    fun `健康数据同步广播发送不抛出异常`() {
        val mockContext = mockk<Context>(relaxed = true)
        val helper = HealthDbHelper(dbPath = "/invalid/path/fitness.db")
        helper.sendSyncBroadcast(mockContext)
        verify { mockContext.sendBroadcast(any<Intent>()) }
    }

    @Test
    fun `智能助理数据库不存在时应优雅返回空而不崩溃`() {
        val assistantDb = PersonalAssistantDb(dbPath = "/invalid/path/assistant.db")
        val travelData = assistantDb.readActiveTravel()
        assertNull("数据库不存在时应返回 null", travelData)
    }

    @Test
    fun `米家客户端在未绑定状态下调用安全返回`() {
        val mockContext = mockk<Context>(relaxed = true)
        val client = MijiaServiceClient(mockContext)

        assertFalse(client.isServiceConnected())
        assertFalse(kotlinx.coroutines.runBlocking { client.setDeviceOn("test_did", true) })

        // 解绑不抛异常
        client.unbindService()
        assertFalse(client.isServiceConnected())
    }

    @Test
    fun `天气客户端在查询异常或空结果时安全返回空`() {
        val mockContext = mockk<Context>(relaxed = true)
        val client = WeatherProviderClient(mockContext, { null }, { null }, { null })
        val weather = client.getWeather()
        assertNull("无网络结果时应返回 null", weather)
    }

    @Test
    fun `闹钟广播接收器在收到不同Action时安全处理`() {
        val receiver = AlarmTriggerReceiver()
        val mockContext = mockk<Context>(relaxed = true)

        // 测试空 Intent
        receiver.onReceive(mockContext, null)

        // 测试无效 Action
        val invalidIntent = Intent("unknown.action")
        receiver.onReceive(mockContext, invalidIntent)

        // 测试有效 Action
        val validIntent = Intent("action.alarm_cancel")
        receiver.onReceive(mockContext, validIntent)

        val snoozeIntent = Intent("action.snooze_cancel")
        receiver.onReceive(mockContext, snoozeIntent)

        val dismissIntent = Intent("android.intent.action.DISMISS_ALARM")
        receiver.onReceive(mockContext, dismissIntent)
    }
}
