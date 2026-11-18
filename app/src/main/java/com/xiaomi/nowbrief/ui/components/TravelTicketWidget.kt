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
 * 差旅出行小组件：所有字段都来自智能助理 travel_table_crgt，读不到就不显示，
 * 检票口（天蓝）/登机口（橙）只在官方真的给了 gate 时高亮。
 */
@Composable
fun TravelTicketWidget(
    ticket: TravelTicketData = TravelTicketData(),
    card: BriefingCard? = null,
    modifier: Modifier = Modifier
) {
    val isFlight = when {
        ticket.ticketType.equals("FLIGHT", ignoreCase = true) -> true
        ticket.ticketType.equals("TRAIN", ignoreCase = true) -> false
        card is FlightCard -> true
        card is TrainCard -> false
        else -> false
    }

    val number = ticket.code.ifEmpty {
        when (card) {
            is FlightCard -> card.flightNo
            is TrainCard -> card.trainNo
            else -> ""
        }
    }
    val depTime = when {
        ticket.depTime > 0 -> ticket.depTime
        card is FlightCard -> card.depTime
        card is TrainCard -> card.depTime
        else -> 0L
    }
    val gate = ticket.gate.ifEmpty {
        when (card) {
            is FlightCard -> card.boardingGate
            is TrainCard -> card.checkInGate
            else -> ""
        }
    }
    val from = ticket.fromStation.ifEmpty {
        when (card) {
            is FlightCard -> card.depAirport
            is TrainCard -> card.fromStation
            else -> ""
        }
    }
    val to = ticket.toStation.ifEmpty {
        when (card) {
            is FlightCard -> card.arrAirport
            is TrainCard -> card.toStation
            else -> ""
        }
    }
    val waitingRoom = ticket.waitingRoom.ifEmpty { (card as? TrainCard)?.waitingRoom.orEmpty() }
    val seat = ticket.seat.ifEmpty {
        when (card) {
            is TrainCard -> card.seat
            is FlightCard -> card.seat
            else -> ""
        }
    }

    if (number.isBlank()) return

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFlight) "✈️ 今日航班" else "🚄 今日行程",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )

                val timeText = if (depTime > 0) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(depTime))
                } else ""
                if (timeText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = timeText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NowBriefColors.EmeraldGreen
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = number,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = NowBriefColors.TextPrimary
                    )
                    if (depTime > 0) {
                        Text(
                            text = if (isFlight) "起飞" else "开车",
                            fontSize = 13.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }

                if (from.isNotBlank() || to.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (from.isNotBlank()) {
                            Text(
                                text = from,
                                fontSize = if (isFlight) 15.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NowBriefColors.TextPrimary
                            )
                        }
                        Text(
                            text = "➔",
                            fontSize = 14.sp,
                            color = NowBriefColors.TextSecondary
                        )
                        if (to.isNotBlank()) {
                            Text(
                                text = to,
                                fontSize = if (isFlight) 15.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NowBriefColors.TextPrimary
                            )
                        }
                    }
                }
            }

            if (gate.isNotBlank() || waitingRoom.isNotBlank() || seat.isNotBlank()) {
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
                        val detail = listOfNotNull(
                            waitingRoom.takeIf { it.isNotBlank() }?.let { "候车厅 $it" },
                            seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                        ).joinToString(" · ")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isFlight) "值机 / 座位" else "候车信息",
                                fontSize = 11.sp,
                                color = NowBriefColors.TextSecondary
                            )
                            Text(
                                text = detail.ifBlank { "待公布" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = NowBriefColors.TextPrimary
                            )
                        }

                        if (gate.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isFlight) "登机口" else "检票口",
                                    fontSize = 12.sp,
                                    color = NowBriefColors.TextSecondary
                                )
                                val gateColor = if (isFlight) NowBriefColors.RingOrange else NowBriefColors.RingSky
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = gateColor.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = gate,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = gateColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
