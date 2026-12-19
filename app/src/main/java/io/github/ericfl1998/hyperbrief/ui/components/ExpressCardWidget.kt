package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 小爱建议快递模块：展示最近包裹的快递公司、物流状态与运单号。
 */
@Composable
fun ExpressCardWidget(
    card: ExpressCard,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val parcels = remember(card.parcels) {
        card.parcels.filter { it.isPendingPickup }
            .sortedByDescending { it.updatedAt }
            .take(3)
    }
    if (parcels.isEmpty()) return

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "快递动态",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            GlassPill(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = run {
                        val arrived = parcels.count { it.isArrivedForPickup }
                        val inTransit = parcels.size - arrived
                        listOfNotNull(
                            arrived.takeIf { it > 0 }?.let { "$it 个可取" },
                            inTransit.takeIf { it > 0 }?.let { "$it 个在途" },
                        ).joinToString(" · ")
                    },
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }

        parcels.forEachIndexed { index, parcel ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 5.dp)
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (index == 0) HyperBriefColors.RingOrange else HyperBriefColors.EmeraldGreen),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = parcel.courier.ifBlank { "快递" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (parcel.updatedAt > 0) {
                            Text(
                                text = formatExpressTime(parcel.updatedAt),
                                fontSize = 11.sp,
                                color = HyperBriefColors.TextTertiary,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                    Text(
                        text = parcel.status,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (parcel.order.isNotBlank()) {
                        Text(
                            text = "运单 ${parcel.order}",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = HyperBriefColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun formatExpressTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    return if (fmt.format(Date(timestamp)) == fmt.format(Date(now))) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
    } else {
        SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(timestamp))
    }
}
