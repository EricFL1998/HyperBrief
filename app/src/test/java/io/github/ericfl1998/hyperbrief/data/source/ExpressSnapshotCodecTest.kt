package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressParcel
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressSnapshotCodecTest {
    @Test
    fun `解析小爱建议快递缓存并按展示标记与更新时间排序`() {
        val older = """{"order":"SF100","logistics_name":"顺丰速运","details":[{"desc":"已签收"}],"detailTime":"1796400000000","displayOnCard":false}"""
        val current = """{"order":"ZTO200","logistics_name":"中通快递","providerName":"菜鸟裹裹","details":[{"desc":"快递状态已更新"}],"detailTime":"1797585000000","displayOnCard":true}"""
        val parcels = ExpressSnapshotCodec.parseCacheRows(
            listOf(
                Triple("inquiry_history_item_SF_100", older, "1796400000000"),
                Triple("inquiry_history_item_ZTO_200", current, "1797585000000")
            )
        )
        assertEquals(2, parcels.size)
        assertEquals("ZTO200", parcels.first().order)
        assertEquals("中通快递", parcels.first().courier)
        assertEquals("菜鸟裹裹", parcels.first().provider)
        assertTrue(parcels.first().displayOnCard)
        assertEquals("SF100", parcels.last().order)
        assertTrue("展示在卡片上的未签收快递才应展示", parcels.first().isPendingPickup)
        org.junit.Assert.assertFalse("已签收的快递不应展示", parcels.last().isPendingPickup)
        org.junit.Assert.assertFalse(
            "即使标记为卡片展示，已完成状态的快递也不应展示",
            ExpressParcel("JD1", "京东", status = "您的订单已完成", displayOnCard = true).isPendingPickup
        )
    }

    @Test
    fun `快递快照编码解码后可进入卡片与通知摘要`() {
        val parcels = listOf(
            ExpressParcel("ZTO200", "中通快递", "ZTO", "菜鸟裹裹", "快递状态已更新", 1797585000000L, true),
            ExpressParcel("JD100", "京东商品快递", "JDKD", "京东商城", "您的快件已送达", 1797500000000L, false)
        )
        val decoded = ExpressSnapshotCodec.decode(ExpressSnapshotCodec.encode(parcels))
        assertEquals(parcels, decoded)

        val payload = FocusNotificationPayload.from(
            BriefingData(timeSlot = TimeSlot.AFTERNOON, cards = listOf(ExpressCard(parcels = decoded))),
            now = 1797586000000L
        )!!
        assertTrue(payload.title.contains("快递动态"))
        assertTrue(payload.title.contains("中通快递"))
        assertTrue(payload.summary.contains("快递状态已更新"))
        assertTrue(payload.summary.contains("另有 1 个包裹"))
    }
}
