package com.mediaarchiver.ui.designsystem

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay

/**
 * Custom Velo Bottom Sheet with scrim, drag handle, navigation/status-bar inset safety, and BackHandler.
 */
@Composable
fun VeloBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion

    if (visible) {
        BackHandler(enabled = true) { onDismiss() }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(VeloMotion.shortTween(reduceMotion)),
        exit = fadeOut(VeloMotion.shortTween(reduceMotion))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .statusBarsPadding()
                .padding(top = VeloSpacing.md)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = modifier
                    .heightIn(max = maxHeight * 0.94f)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .animateEnterExit(
                        enter = slideInVertically(VeloMotion.bouncySpring(reduceMotion)) { it / 3 },
                        exit = slideOutVertically(VeloMotion.shortTween(reduceMotion)) { it / 3 }
                    )
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(colors.surface)
                    .border(
                        width = 1.5.dp,
                        color = colors.hairline,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 5.5.dp)
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(colors.hairline.copy(alpha = 0.85f))
                    )
                }
                content()
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
            }
        }
    }
}

/**
 * Custom Velo centered Bento Dialog.
 */
@Composable
fun VeloDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = null,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()

    if (visible) {
        BackHandler(enabled = true) { onDismiss() }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(VeloMotion.shortTween(reduceMotion)),
        exit = fadeOut(VeloMotion.shortTween(reduceMotion))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(VeloSpacing.lg),
            contentAlignment = Alignment.Center
        ) {
            VeloBentoCard(
                tone = VeloCardTone.Elevated,
                cornerRadius = VeloRadii.xl,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(VeloSpacing.lg),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .animateEnterExit(
                        enter = scaleIn(VeloMotion.popSpring(reduceMotion), initialScale = 0.88f),
                        exit = scaleOut(VeloMotion.shortTween(reduceMotion), targetScale = 0.92f)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.headline.copy(lineHeight = 1.45.em),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(VeloSpacing.sm))
                content()
                Spacer(modifier = Modifier.height(VeloSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    if (dismissLabel != null) {
                        VeloButton(
                            text = dismissLabel,
                            onClick = onDismiss,
                            variant = VeloButtonVariant.Ghost,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    VeloButton(
                        text = confirmLabel,
                        onClick = {
                            if (destructive) haptics.destructive() else haptics.confirm()
                            onConfirm()
                        },
                        variant = if (destructive) VeloButtonVariant.Destructive else VeloButtonVariant.Primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Stable
class VeloToastState {
    var message by mutableStateOf<String?>(null)
        private set
    var isError by mutableStateOf(false)
        private set
    var sequence by mutableStateOf(0)
        private set

    fun show(text: String, error: Boolean = false) {
        message = text
        isError = error
        sequence++
    }

    fun dismiss() {
        message = null
    }
}

@Composable
fun rememberVeloToastState(): VeloToastState = remember { VeloToastState() }

/**
 * Floating pill toast that sits comfortably above the Floating Dock.
 */
@Composable
fun VeloToastHost(
    state: VeloToastState,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val currentMsg = state.message

    LaunchedEffect(state.sequence) {
        if (currentMsg != null) {
            delay(2800L)
            state.dismiss()
        }
    }

    AnimatedVisibility(
        visible = currentMsg != null,
        enter = fadeIn(VeloMotion.shortTween(reduceMotion)) +
            slideInVertically(VeloMotion.gentleSpring(reduceMotion)) { it / 2 },
        exit = fadeOut(VeloMotion.shortTween(reduceMotion)) +
            slideOutVertically(VeloMotion.shortTween(reduceMotion)) { it / 2 },
        modifier = modifier
    ) {
        if (currentMsg != null) {
            val dotColor = if (state.isError) colors.danger else colors.accent
            val rimColor = veloLipColor(dotColor, colors.isDark).copy(alpha = 0.45f)
            Box(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(rimColor)
                    .padding(bottom = 3.dp)
            ) {
                Row(
                    modifier = Modifier
                        .shadow(8.dp, RoundedCornerShape(VeloRadii.pill), ambientColor = colors.shadowColor)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surfaceHigh)
                        .border(1.5.dp, dotColor.copy(alpha = 0.55f), RoundedCornerShape(VeloRadii.pill))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { state.dismiss() }
                        .padding(horizontal = VeloSpacing.md, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = currentMsg,
                        style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

/** Identity destructive-action confirmation: consequence first, cancel always visible. */
@Composable
fun VeloConfirmSheet(
    visible: Boolean,
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(text = title, style = VeloDS.type.headline.copy(lineHeight = 1.45.em), color = colors.textPrimary)
        Text(text = message, style = VeloDS.type.body, color = colors.textSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            VeloButton(
                text = cancelLabel,
                onClick = onDismiss,
                variant = VeloButtonVariant.Secondary,
                modifier = Modifier.weight(1f)
            )
            VeloButton(
                text = confirmLabel,
                onClick = {
                    haptics.destructive()
                    onConfirm()
                },
                variant = VeloButtonVariant.Destructive,
                leadingIcon = VeloIcons.Delete,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
