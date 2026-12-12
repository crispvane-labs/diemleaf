package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crispvanelabs.diemleaf.core.model.DeliveryMode

/**
 * Unified 4-button Alerts selector used across Calendar, Reminders, Integrated, and Quick Add.
 *
 * Exact button order, labels, and light/dark color scheme:
 * 1. "No alert"                      — Dark: White bg / Black text; Light: Black bg / White text
 * 2. "Notify with no alarm"          — Light: White bg / Black text; Dark: Black bg / White text
 * 3. "Notify with alarm"             — Dark: White bg / Black text; Light: Black bg / White text
 * 4. "Notify with alarm & vibration" — Light: White bg / Black text; Dark: Black bg / White text
 */
enum class DiemleafAlertChoice(
    val label: String,
    val deliveryMode: DeliveryMode,
    val lightModeBlackBackground: Boolean,
) {
    NO_ALERT(
        label = "No alert",
        deliveryMode = DeliveryMode.NONE,
        lightModeBlackBackground = true,
    ),
    NOTIFY_NO_ALARM(
        label = "Notify with no alarm",
        deliveryMode = DeliveryMode.SILENT_POPUP,
        lightModeBlackBackground = false,
    ),
    NOTIFY_WITH_ALARM(
        label = "Notify with alarm",
        deliveryMode = DeliveryMode.AUDIBLE_ALARM,
        lightModeBlackBackground = true,
    ),
    NOTIFY_WITH_ALARM_AND_VIBRATION(
        label = "Notify with alarm & vibration",
        deliveryMode = DeliveryMode.AUDIBLE_VIBRATE_ALARM,
        lightModeBlackBackground = false,
    );

    companion object {
        fun fromDeliveryMode(mode: DeliveryMode): DiemleafAlertChoice = when (mode) {
            DeliveryMode.NONE -> NO_ALERT
            DeliveryMode.SILENT_POPUP, DeliveryMode.NOTIFICATION -> NOTIFY_NO_ALARM
            DeliveryMode.AUDIBLE_ALARM, DeliveryMode.HIGH_PRIORITY_ALERT -> NOTIFY_WITH_ALARM
            DeliveryMode.AUDIBLE_VIBRATE_ALARM -> NOTIFY_WITH_ALARM_AND_VIBRATION
        }
    }
}

@Composable
fun DiemleafAlertSelector(
    selectedMode: DeliveryMode,
    onSelectMode: (DeliveryMode) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Alerts",
) {
    val isLightMode = DiemleafButtonStyles.isLightTheme()
    val selectedChoice = DiemleafAlertChoice.fromDeliveryMode(selectedMode)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        DiemleafAlertChoice.entries.forEach { choice ->
            val isSelected = choice == selectedChoice
            val useBlackBg = if (isLightMode) {
                choice.lightModeBlackBackground
            } else {
                !choice.lightModeBlackBackground
            }
            val bgColor = if (useBlackBg) Color.Black else Color.White
            val fgColor = if (useBlackBg) Color.White else Color.Black
            val outlineColor = if (useBlackBg) Color.White else Color.Black
            val displayText = if (isSelected) "✓ ${choice.label}" else choice.label

            OutlinedButton(
                onClick = { onSelectMode(choice.deliveryMode) },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bgColor,
                    contentColor = fgColor,
                ),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = outlineColor,
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = displayText,
                    color = fgColor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
