package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * 差旅出行卡片：读取智能助理的 crgt、手动与短信行程表，
 * 出发时间作为首屏最大信息，并结合高德通勤耗时给出建议出发时间。
 */
@Composable
fun TravelTicketWidget(
    ticket: TravelTicketData = TravelTicketData(),
    card: BriefingCard? = null,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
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
    val waitingRoom = ticket.waitingRoom.ifEmpty {
        (card as? TrainCard)?.waitingRoom.orEmpty()
    }
    val seat = ticket.seat.ifEmpty {
        when (card) {
            is TrainCard -> card.seat
            is FlightCard -> card.seat
            else -> ""
        }
    }
    val leaveBy = when (card) {
        is TrainCard -> card.leaveByTime
        is FlightCard -> card.leaveByTime
        else -> 0L
    }
    val commuteMinutes = when (card) {
        is TrainCard -> card.commuteMinutes
        is FlightCard -> card.commuteMinutes
        else -> 0
    }
    val trafficCondition = when (card) {
        is TrainCard -> card.trafficCondition
        is FlightCard -> card.trafficCondition
        else -> ""
    }

    if (number.isBlank()) return

    val timeText = if (depTime > 0) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(depTime))
    } else {
        ""
    }
    val dateText = if (depTime > 0) {
        SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(depTime))
    } else {
        ""
    }
    val dayPrefix = if (depTime > 0) {
        val zone = ZoneId.systemDefault()
        val today = Instant.now().atZone(zone).toLocalDate()
        val depDate = Instant.ofEpochMilli(depTime).atZone(zone).toLocalDate()
        when (depDate.toEpochDay() - today.toEpochDay()) {
            0L -> "今日"
            1L -> "明日"
            else -> "行程"
        }
    } else {
        "出行"
    }
    val adviceTitle = if (leaveBy > 0L) "建议 ${clock(leaveBy)} 从家里出发" else ""
    val adviceSubtitle = if (leaveBy > 0L) {
        buildList {
            add("根据高德地图")
            if (trafficCondition.isNotBlank()) add("路况${trafficCondition.trim()}")
            if (commuteMinutes > 0) add("约 $commuteMinutes 分钟")
        }.joinToString(" · ")
    } else {
        ""
    }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isFlight) "${dayPrefix}航班" else "${dayPrefix}行程",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            if (dateText.isNotBlank()) {
                GlassPill(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = dateText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = HyperBriefColors.TextSecondary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "出发时间",
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextSecondary,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeText.ifBlank { "--:--" },
                        fontSize = 42.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                        color = HyperBriefColors.TextPrimary,
                    )
                    if (timeText.isNotBlank()) {
                        Text(
                            text = if (isFlight) " 起飞" else " 发车",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HyperBriefColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
            }
            Text(
                text = number,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, bottom = 5.dp),
            )
        }

        if (from.isNotBlank() || to.isNotBlank()) {
            Text(
                text = listOf(from.trim(), to.trim()).filter { it.isNotBlank() }.joinToString("  →  "),
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (adviceTitle.isNotBlank()) {
            GlassPill(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.12f),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = adviceTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.EmeraldGreen,
                    )
                    if (adviceSubtitle.isNotBlank()) {
                        Text(
                            text = adviceSubtitle,
                            fontSize = 11.sp,
                            color = HyperBriefColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (gate.isNotBlank() || waitingRoom.isNotBlank() || seat.isNotBlank()) {
            GlassPill(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isFlight) "值机 / 座位" else "候车信息",
                            fontSize = 11.sp,
                            color = HyperBriefColors.TextSecondary,
                        )
                        val detail = listOfNotNull(
                            waitingRoom.takeIf { it.isNotBlank() }?.let { "候车厅 $it" },
                            seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                        ).joinToString(" · ")
                        Text(
                            text = detail.ifBlank { "待公布" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HyperBriefColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (gate.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (isFlight) "登机口" else "检票口",
                                fontSize = 12.sp,
                                color = HyperBriefColors.TextSecondary,
                            )
                            Text(
                                text = gate,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFlight) {
                                    HyperBriefColors.RingOrange
                                } else {
                                    HyperBriefColors.RingSky
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun clock(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
