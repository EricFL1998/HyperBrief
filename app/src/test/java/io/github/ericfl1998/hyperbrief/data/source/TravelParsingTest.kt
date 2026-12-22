package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class TravelParsingTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `depTime 支持 epoch 毫秒与秒`() {
        assertEquals(1730788200000L, TravelTimeParser.parse("1730788200000", 0L, zone))
        assertEquals(1730788200000L, TravelTimeParser.parse("1730788200", 0L, zone))
    }

    @Test
    fun `depTime 支持官方常见的日期时间字符串`() {
        val expected = java.time.LocalDateTime.of(2024, 11, 5, 14, 30)
            .atZone(zone).toInstant().toEpochMilli()

        assertEquals(expected, TravelTimeParser.parse("2024-11-05 14:30", 0L, zone))
        assertEquals(expected, TravelTimeParser.parse("2024-11-05 14:30:00", 0L, zone))
        assertEquals(expected, TravelTimeParser.parse("2024-11-05T14:30", 0L, zone))
        assertEquals(expected, TravelTimeParser.parse("202411051430", 0L, zone))
        assertEquals(expected, TravelTimeParser.parse("2024/11/05 14:30", 0L, zone))
        assertEquals(expected, TravelTimeParser.parse("2024/11/5 14:30:00", 0L, zone))
    }

    @Test
    fun `crgt 加密车次号可从 jumpLink 提取`() {
        val nowMillis = java.time.LocalDateTime.of(2026, 12, 21, 20, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val ticket = TravelRowMapper.toTicket(
            TravelRow(
                trainNo = "U7kfEVAmNgkVLWSLFqFK2xIFH4MSES4eVXFsl/d4XrKb",
                travelType = 2,
                depStation = "奉化",
                arrStation = "宁波",
                depTimeRaw = "2026/12/30 10:08",
                arrTimeRaw = "2026/12/30 10:26",
                waitingRoom = null,
                platform = null,
                gate = null,
                seat = "nrDSQfw3OrGmKLoVudJ5rSBzrNhNg55hZa+Wsm7XecNkBcM=",
                jumpLink = """{"deepLink":{"url":"com.12306://12306/business?appId=60000013&url=/www/index-middle-page.html?need_call_method=true&showTitleBar=false&station_train_code=T7508&train_date=20261230&train_code=T7508"}}"""
            ),
            nowMillis = nowMillis
        )
        assertEquals("T7508", ticket?.code)
        assertEquals("奉化", ticket?.fromStation)
        assertEquals("宁波", ticket?.toStation)
        assertEquals("2026-12-30", java.time.Instant.ofEpochMilli(ticket!!.depTime).atZone(zone).toLocalDate().toString())
    }

    @Test
    fun `无法解析的时间返回 null`() {
        assertNull(TravelTimeParser.parse(null, 0L, zone))
        assertNull(TravelTimeParser.parse("", 0L, zone))
        assertNull(TravelTimeParser.parse("not-a-time", 0L, zone))
    }

    @Test
    fun `行程映射使用 depStation arrStation 与真实等待室`() {
        val nowMillis = 1730788200000L
        val ticket = TravelRowMapper.toTicket(
            TravelRow(
                trainNo = "G1234",
                travelType = 2,
                depStation = "北京南",
                arrStation = "上海虹桥",
                depTimeRaw = "1730788200000",
                arrTimeRaw = "",
                waitingRoom = "2F",
                platform = "5",
                gate = "14B",
                seat = "05车12F"
            ),
            nowMillis = nowMillis
        )

        assertEquals("G1234", ticket?.code)
        assertEquals("北京南", ticket?.fromStation)
        assertEquals("上海虹桥", ticket?.toStation)
        assertEquals("14B", ticket?.gate)
        assertEquals("2F", ticket?.waitingRoom)
        assertEquals("05车12F", ticket?.seat)
        assertEquals("TRAIN", ticket?.ticketType)
    }

    @Test
    fun `只选择未出发或两小时内刚出发的最近行程`() {
        val nowMillis = 1730788200000L
        val rows = listOf(
            TravelRow("G100", 2, "A", "B", "1730781000000", null, null, null, "1", null), // -2h 内
            TravelRow("G500", 2, "A", "C", "1730791800000", null, null, null, "2", null), // +1h（更近）
            TravelRow("G900", 2, "A", "D", "1730600000000", null, null, null, "3", null)  // 已过期
        )

        val selected = TravelRowMapper.selectActive(rows, nowMillis)
        assertEquals("G500", selected?.code)
    }

    @Test
    fun `智能助理 travelType 1 为航班 2 为火车`() {
        val flight = TravelRowMapper.toTicket(
            TravelRow(
                trainNo = "MU5101",
                travelType = 1,
                depStation = "大兴",
                arrStation = "虹桥",
                depTimeRaw = "1730788200000",
                arrTimeRaw = null,
                waitingRoom = null,
                platform = null,
                gate = "B26",
                seat = "32A"
            ),
            nowMillis = 1730788200000L
        )

        assertEquals("FLIGHT", flight?.ticketType)
        assertEquals("B26", flight?.gate)
    }

    @Test
    fun `手动车票日期与时间合并并识别为火车票`() {
        val nowMillis = java.time.LocalDateTime.of(2026, 12, 18, 17, 30)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals("2026-12-19 17:26:00", TravelRowMapper.combineDateTime("2026-12-19", "17:26:00"))

        val ticket = TravelRowMapper.toTicket(
            TravelRow(
                trainNo = "TEST",
                travelType = 2,
                depStation = "奉化",
                arrStation = "上海",
                depTimeRaw = TravelRowMapper.combineDateTime("2026-12-19", "17:26:00"),
                arrTimeRaw = TravelRowMapper.combineDateTime("2026-12-19", "22:26:00"),
                waitingRoom = null,
                platform = null,
                gate = null,
                seat = null
            ),
            nowMillis = nowMillis
        )

        assertEquals("TEST", ticket?.code)
        assertEquals("TRAIN", ticket?.ticketType)
        assertEquals("奉化", ticket?.fromStation)
        assertEquals("上海", ticket?.toStation)
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 19, 17, 26).atZone(zone).toInstant().toEpochMilli(),
            ticket?.depTime
        )
    }

    @Test
    fun `多个换乘行程全部保留并按出发时间排序`() {
        val nowMillis = java.time.LocalDateTime.of(2026, 12, 30, 8, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val rows = listOf(
            TravelRow("T7508", 2, "奉化", "宁波", "2026/12/30 10:08", "2026/12/30 10:26", null, null, null, null),
            TravelRow("V848", 2, "宁波", "衢州", "2026/12/30 10:56", "2026/12/30 16:02", null, null, null, null),
            TravelRow("T2334", 2, "玉山南", "奉化", "2027/01/01 15:40", "2027/01/01 19:33", null, null, null, null)
        )
        val selected = TravelRowMapper.selectActiveList(rows, nowMillis)
        assertEquals(listOf("T7508", "V848", "T2334"), selected.map { it.code })
        assertEquals("T7508", TravelRowMapper.selectActive(rows, nowMillis)?.code)
    }

    @Test
    fun `行程状态从智能助理透传到快照并默认已购买`() {
        val now = java.time.LocalDateTime.of(2026, 12, 21, 20, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val ticket = TravelRowMapper.toTicket(
            TravelRow("T7508", 2, "奉化", "宁波", "2026/12/30 10:08", "2026/12/30 10:26",
                null, null, null, null, ticketStatus = "已支付"),
            nowMillis = now
        )
        assertEquals("已支付", ticket?.ticketStatus)
        val decoded = TravelSnapshotCodec.decodeList(TravelSnapshotCodec.encode(listOf(ticket!!)), now)
        assertEquals("已支付", decoded.first().ticketStatus)
    }

    @Test
    fun `快照编解码支持多行程并兼容旧单行程格式`() {
        val now = java.time.LocalDateTime.of(2026, 12, 30, 8, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val dep1 = now + 2 * 60 * 60_000L
        val dep2 = now + 3 * 60 * 60_000L
        val trips = listOf(
            TravelTicketData("TRAIN", "T7508", dep1, fromStation = "奉化", toStation = "宁波"),
            TravelTicketData("TRAIN", "V848", dep2, fromStation = "宁波", toStation = "衢州")
        )
        val decoded = TravelSnapshotCodec.decodeList(TravelSnapshotCodec.encode(trips), now)
        assertEquals(listOf("T7508", "V848"), decoded.map { it.code })
        val legacy = """{"type":"TRAIN","code":"OLD1","depTime":$dep1,"gate":"","from":"A","to":"B","waitingRoom":"","platform":"","seat":""}"""
        assertEquals(listOf("OLD1"), TravelSnapshotCodec.decodeList(legacy, now).map { it.code })
    }
}