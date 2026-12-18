package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * 差旅出行卡片：读取智能助理的 crgt、手动与短信行程表，
 * 视觉按三星 Now brief 的 16dp 内边距、大号车次/航班号与胶囊信息区组织。
 */
@Composable
fun TravelTicketWidget(
    ticket: TravelTicketData = TravelTicketData(),
    card: io.github.ericfl1998.hyperbrief.data.model.BriefingCard? = null,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier
) {
    val isFlight = when {
        ticket.ticketType.equals("FLIGHT", ignoreCase = true) -> true
        ticket.ticketType.equals("TRAIN", ignoreCase = true) -> false
        card is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> true
        card is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> false
        else -> false
    }

    val number = ticket.code.ifEmpty {
        when (card) {
            is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.flightNo
            is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.trainNo
            else -> ""
        }
    }
    val depTime = when {
        ticket.depTime > 0 -> ticket.depTime
        card is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.depTime
        card is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.depTime
        else -> 0L
    }
    val gate = ticket.gate.ifEmpty {
        when (card) {
            is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.boardingGate
            is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.checkInGate
            else -> ""
        }
    }
    val from = ticket.fromStation.ifEmpty {
        when (card) {
            is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.depAirport
            is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.fromStation
            else -> ""
        }
    }
    val to = ticket.toStation.ifEmpty {
        when (card) {
            is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.arrAirport
            is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.toStation
            else -> ""
        }
    }
    val waitingRoom = ticket.waitingRoom.ifEmpty {
        (card as? io.github.ericfl1998.hyperbrief.data.model.TrainCard)?.waitingRoom.orEmpty()
    }
    val seat = ticket.seat.ifEmpty {
        when (card) {
            is io.github.ericfl1998.hyperbrief.data.model.TrainCard -> card.seat
            is io.github.ericfl1998.hyperbrief.data.model.FlightCard -> card.seat
            else -> ""
        }
    }

    if (number.isBlank()) return

    val timeText = if (depTime > 0) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(depTime))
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

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
            if (timeText.isNotBlank()) {
                GlassPill(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = timeText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = number,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = HyperBriefColors.TextPrimary,
                )
                if (depTime > 0) {
                    Text(
                        text = if (isFlight) "起飞" else "开车",
                        fontSize = 12.sp,
                        color = HyperBriefColors.TextSecondary,
                    )
                }
            }

            if (from.isNotBlank() || to.isNotBlank()) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (from.isNotBlank()) {
                        Text(
                            text = from,
                            fontSize = if (isFlight) 15.sp else 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(
                        text = " → ",
                        fontSize = 14.sp,
                        color = HyperBriefColors.TextSecondary,
                    )
                    if (to.isNotBlank()) {
                        Text(
                            text = to,
                            fontSize = if (isFlight) 15.sp else 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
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
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
