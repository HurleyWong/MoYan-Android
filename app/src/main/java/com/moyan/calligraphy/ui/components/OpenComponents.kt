package com.moyan.calligraphy.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.ui.theme.Open
import com.moyan.calligraphy.ui.theme.OpenMedium
import com.moyan.calligraphy.ui.theme.OpenNormal
import com.moyan.calligraphy.ui.theme.OpenSemiBold
import com.moyan.calligraphy.ui.theme.PillShape
import com.moyan.calligraphy.ui.theme.RadiusCard
import com.moyan.calligraphy.ui.theme.RadiusMd
import com.moyan.calligraphy.ui.theme.TnumStyle
import com.moyan.calligraphy.ui.theme.openCard

enum class OpenBadgeTone {
    NEUTRAL,
    INFO,
    SUCCESS,
    WARNING,
    DANGER,
    TEAL
}

/**
 * OpenUI pill badge: crisp weight-560 ink on soft semantic wash with tabular numbers.
 */
@Composable
fun OpenBadge(
    text: String,
    tone: OpenBadgeTone = OpenBadgeTone.NEUTRAL,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val t = Open
    val (fg, bg) = when (tone) {
        OpenBadgeTone.NEUTRAL -> t.ink to t.surface
        OpenBadgeTone.INFO -> t.brand to t.brandSoft
        OpenBadgeTone.SUCCESS -> t.success to t.successSoft
        OpenBadgeTone.WARNING -> t.warning to t.warningSoft
        OpenBadgeTone.DANGER -> t.danger to t.dangerSoft
        OpenBadgeTone.TEAL -> t.teal to t.tealSoft
    }
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(bg, PillShape)
            .border(0.6.dp, fg.copy(alpha = 0.16f), PillShape)
            .defaultMinSize(minHeight = 22.dp)
            .padding(horizontal = 8.dp, vertical = 2.5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(12.dp), tint = fg)
        }
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = OpenMedium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style = TnumStyle
        )
    }
}

/**
 * OpenUI selectable chip: flips to inverted high-contrast `Open.ink` fill when selected.
 */
@Composable
fun OpenSelectChip(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    swatch: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    val bg = if (selected) t.ink else t.surface
    val fg = if (selected) t.onInk else t.ink
    val subFg = if (selected) t.onInk.copy(alpha = 0.72f) else t.muted
    val border = if (selected) t.ink else t.borderStrong

    Row(
        modifier = modifier
            .clip(if (subtitle == null) PillShape else RadiusMd)
            .background(bg)
            .border(1.dp, border, if (subtitle == null) PillShape else RadiusMd)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = if (subtitle == null) 6.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (swatch != null) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, if (selected) t.onInk.copy(alpha = 0.45f) else t.borderStrong, CircleShape)
            )
        }
        Column {
            Text(
                text = title,
                color = fg,
                fontSize = 12.sp,
                fontWeight = if (selected) OpenSemiBold else OpenMedium,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                softWrap = false
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = subFg,
                    fontSize = 10.sp,
                    fontWeight = OpenNormal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * OpenUI grouped block (1dp hairline card with eyebrow label above).
 */
@Composable
fun OpenGroup(
    label: String = "",
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                color = Open.muted,
                fontSize = 12.sp,
                fontWeight = OpenMedium,
                letterSpacing = 0.2.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp, top = 2.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .openCard(RadiusCard)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            content = content
        )
    }
}

@Composable
fun OpenDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(vertical = 8.dp),
        thickness = 0.8.dp,
        color = Open.border
    )
}

@Composable
fun OpenToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val t = Open
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = t.ink,
                fontSize = 13.5.sp,
                fontWeight = OpenMedium,
                letterSpacing = (-0.15).sp
            )
            Text(
                text = subtitle,
                color = t.muted,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontWeight = OpenNormal
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = t.onInk,
                checkedTrackColor = t.ink,
                uncheckedThumbColor = t.muted,
                uncheckedTrackColor = t.surfaceStrong,
                uncheckedBorderColor = t.borderStrong
            )
        )
    }
}

@Composable
fun OpenPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val t = Open
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (destructive) t.danger else t.ink,
            contentColor = if (destructive) Color.White else t.onInk,
            disabledContainerColor = t.surfaceStrong,
            disabledContentColor = t.faint
        ),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = OpenSemiBold,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun OpenSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val t = Open
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        border = BorderStroke(1.dp, t.borderStrong),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = t.ink),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = OpenMedium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun openUIFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Open.ink,
    unfocusedBorderColor = Open.borderStrong,
    focusedContainerColor = Open.canvas,
    unfocusedContainerColor = Open.surface,
    focusedTextColor = Open.ink,
    unfocusedTextColor = Open.ink,
    cursorColor = Open.ink,
    focusedLabelColor = Open.ink,
    unfocusedLabelColor = Open.muted
)

@Composable
fun OpenToastPill(text: String, modifier: Modifier = Modifier) {
    val t = Open
    Surface(
        modifier = modifier,
        shape = PillShape,
        color = t.ink,
        shadowElevation = 3.dp
    ) {
        Text(
            text = text,
            color = t.onInk,
            fontSize = 12.sp,
            fontWeight = OpenMedium,
            letterSpacing = (-0.1).sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
