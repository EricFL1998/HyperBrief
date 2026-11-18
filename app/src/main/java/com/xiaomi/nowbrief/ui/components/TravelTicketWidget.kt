package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.BriefingCard
import com.xiaomi.nowbrief.data.model.FlightCard
import com.xiaomi.nowbrief.data.model.TrainCard
import com.xiaomi.nowbrief.data.model.TravelTicketData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 官方 1:1 差旅出行小组件 (TravelTicketWidget)
 * - 高铁模式: 🚄 今日行程 · 正点 🟢，候车厅 2F，天蓝高亮检票口 14B (NowBriefColors.RingSky)
 * - 航班模式: ✈️ 今日航班 · 正常 🟢，登机口 B26 橙色高亮 (NowBriefColors.RingOrange)，值机柜台 H12，座位 32A
 * - 26dp 圆角卡片，双重入参兼容 (TravelTicketData 或 BriefingCard)
 */
@Composable
fun TravelTicketWidget(
    ticket: TravelTicketData = TravelTicketData(),
    card: BriefingCard = TrainCard(
        id = "default_train",
        trainNo = "G1234",
        depTime = System.currentTimeMillis() + 3600000L
    ),
    modifier: Modifier = Modifier
) {
    val isFlight = when {
        ticket.ticketType.equals("FLIGHT", ignoreCase = true) -> true
        ticket.ticketType.equals("TRAIN", ignoreCase = true) -> false
        card is FlightCard -> true
        card is TrainCard -> false
        else -> false
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isFlight) {
                val flightNo = when {
                    ticket.code.isNotBlank() -> ticket.code
                    card is FlightCard && card.flightNo.isNotBlank() -> card.flightNo
                    else -> "CA1234"
                }
                val depTime = when {
                    ticket.depTime > 0 -> ticket.depTime
                    card is FlightCard && card.depTime > 0 -> card.depTime
                    else -> System.currentTimeMillis() + 5400000L
                }
                val gate = when {
                    ticket.gate.isNotBlank() -> ticket.gate
                    card is FlightCard && card.boardingGate.isNotBlank() -> card.boardingGate
                    else -> "B26"
                }
                val depAirport = if (card is FlightCard && card.depAirport.isNotBlank()) card.depAirport else "首都 T3"
                val arrAirport = if (card is FlightCard && card.arrAirport.isNotBlank()) card.arrAirport else "虹桥 T2"

                FlightTicketContent(
                    flightNo = flightNo,
                    depTime = depTime,
                    gate = gate,
                    depAirport = depAirport,
                    arrAirport = arrAirport
                )
            } else {
                val trainNo = when {
                    ticket.code.isNotBlank() -> ticket.code
                    card is TrainCard && card.trainNo.isNotBlank() -> card.trainNo
                    else -> "G1234"
                }
                val depTime = when {
                    ticket.depTime > 0 -> ticket.depTime
                    card is TrainCard && card.depTime > 0 -> card.depTime
                    else -> System.currentTimeMillis() + 3600000L
                }
                val gate = when {
                    ticket.gate.isNotBlank() -> ticket.gate
                    card is TrainCard && card.checkInGate.isNotBlank() -> card.checkInGate
                    else -> "14B"
                }
                val fromStation = if (card is TrainCard && card.fromStation.isNotBlank()) card.fromStation else "北京南"
                val toStation = if (card is TrainCard && card.toStation.isNotBlank()) card.toStation else "上海虹桥"

                TrainTicketContent(
                    trainNo = trainNo,
                    depTime = depTime,
                    gate = gate,
                    fromStation = fromStation,
                    toStation = toStation
                )
            }
        }
    }
}

@Composable
private fun TrainTicketContent(
    trainNo: String,
    depTime: Long,
    gate: String,
    fromStation: String,
    toStation: String
) {
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(depTime))

    // 顶部标题行: 🚄 今日行程 · 正点 🟢
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "🚄 今日行程",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = NowBriefColors.TextPrimary
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
        ) {
            Text(
                text = "正点 🟢",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.EmeraldGreen
            )
        }
    }

    // 车次与起止站
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = trainNo,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = "$timeStr 开车",
                fontSize = 13.sp,
                color = NowBriefColors.TextSecondary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = fromStation,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = "➔",
                fontSize = 14.sp,
                color = NowBriefColors.TextSecondary
            )
            Text(
                text = toStation,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
        }
    }

    // 重点信息卡片: 候车厅 2F，天蓝检票口 14B
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = NowBriefDimensions.NestedBoxShape,
        color = NowBriefColors.NestedBoxBackground
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "候车信息",
                    fontSize = 11.sp,
                    color = NowBriefColors.TextSecondary
                )
                Text(
                    text = "候车厅 2F · 05车 12F",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NowBriefColors.TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "检票口",
                    fontSize = 12.sp,
                    color = NowBriefColors.TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.RingSky.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = gate,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = NowBriefColors.RingSky
                    )
                }
            }
        }
    }
}

@Composable
private fun FlightTicketContent(
    flightNo: String,
    depTime: Long,
    gate: String,
    depAirport: String,
    arrAirport: String
) {
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(depTime))

    // 顶部标题行: ✈️ 今日航班 · 正常 🟢
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "✈️ 今日航班",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = NowBriefColors.TextPrimary
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
        ) {
            Text(
                text = "正常 🟢",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.EmeraldGreen
            )
        }
    }

    // 航班号与起降机场
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = flightNo,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = "$timeStr 起飞",
                fontSize = 13.sp,
                color = NowBriefColors.TextSecondary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = depAirport,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = "➔",
                fontSize = 14.sp,
                color = NowBriefColors.TextSecondary
            )
            Text(
                text = arrAirport,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
        }
    }

    // 重点信息卡片: 登机口 B26 燃动橙高亮，值机柜台 H12，座位 32A
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = NowBriefDimensions.NestedBoxShape,
        color = NowBriefColors.NestedBoxBackground
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "值机 / 座位",
                    fontSize = 11.sp,
                    color = NowBriefColors.TextSecondary
                )
                Text(
                    text = "柜台 H12 · 座位 32A",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = NowBriefColors.TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "登机口",
                    fontSize = 12.sp,
                    color = NowBriefColors.TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.RingOrange.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = gate,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = NowBriefColors.RingOrange
                    )
                }
            }
        }
    }
}
