package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VeloIconAction(
    label: String,
    icon: ImageVector? = null,
    glyph: String? = null,
    selected: Boolean = false,
    accentColor: Color? = null,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lip = 3.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "icon_action_press_y"
    )
    val lipColor = if (selected) {
        veloLipColor(accent, colors.isDark)
    } else if (colors.isDark) {
        lerp(colors.hairline, Color.Black, 0.38f)
    } else {
        lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }
    val tileShape = RoundedCornerShape(15.dp)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 46.dp + lip)
                    .clip(tileShape)
                    .background(lipColor)
                    .padding(bottom = lip)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(y = pressOffsetY)
                        .clip(tileShape)
                        .background(if (selected) accent else colors.surfaceHigh)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) accent else colors.hairline,
                            shape = tileShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) Color.White else accent,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = glyph ?: "",
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) Color.White else accent,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.danger)
                        .border(1.5.dp, colors.surface, CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = VeloDS.type.monoTabular.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            color = if (selected) accent else colors.textSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}
