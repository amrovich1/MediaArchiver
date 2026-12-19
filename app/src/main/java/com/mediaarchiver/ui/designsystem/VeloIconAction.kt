package com.mediaarchiver.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    val accent = accentColor ?: colors.accent
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accent else colors.surfaceHigh)
                    .border(1.dp, if (selected) accent else colors.hairline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (icon != null) {
                    Icon(imageVector = icon, contentDescription = label, tint = if (selected) Color.White else accent, modifier = Modifier.size(22.dp))
                } else {
                    Text(text = glyph ?: "", style = VeloDS.type.title, color = if (selected) Color.White else accent, maxLines = 1)
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier.clip(CircleShape).background(colors.danger).padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = badgeCount.toString(), style = VeloDS.type.monoTabular, color = Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
            color = if (selected) accent else colors.textSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}
