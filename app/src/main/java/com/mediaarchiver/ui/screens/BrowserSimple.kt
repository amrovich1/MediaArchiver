package com.mediaarchiver.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloIdleBreath
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import kotlinx.coroutines.delay
import java.net.HttpURLConnection
import java.net.URL

internal val BrowserMarkerGreen = Color(0xFF58CC02)
internal val BrowserMarkerGreenLip = Color(0xFF46A302)

@Composable
internal fun isArabicUi(): Boolean =
    LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

private val quality = Regex("(?<![0-9])(2160|1440|1080|720|480|360|240|144)p", RegexOption.IGNORE_CASE)

/** The words a person would use for an item. Never a URL or a streaming term. */
internal fun simpleName(entry: CapturedBrowserMedia, ar: Boolean): String {
    val path = entry.item.url.substringBefore('?').substringBefore('#').lowercase()
    val ext = path.substringAfterLast('/').substringAfterLast('.', "")
    val type = when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp") -> if (ar) "صورة" else "Image"
        ext in setOf("zip", "rar", "7z") -> if (ar) "ملف مضغوط" else "ZIP file"
        ext == "pdf" -> if (ar) "ملف PDF" else "PDF file"
        ext == "apk" -> if (ar) "تطبيق" else "App"
        entry.kind == SniffMediaKind.AUDIO -> if (ar) "صوت" else "Audio"
        entry.kind == SniffMediaKind.ARCHIVE_OR_DOC -> if (ar) "ملف" else "File"
        else -> if (ar) "فيديو" else "Video"
    }
    val height = quality.find(entry.item.url)?.groupValues?.get(1)
    val bytes = entry.probedSizeBytes ?: entry.item.sizeBytes
    val size = (bytes as? Long)?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f MB", it / 1_048_576.0) }
    return listOfNotNull(type, height?.let { "${it}p" }, size).joinToString(" · ")
}

internal fun simpleMediaIcon(entry: CapturedBrowserMedia): ImageVector {
    val path = entry.item.url.substringBefore('?').substringBefore('#').lowercase()
    val ext = path.substringAfterLast('/').substringAfterLast('.', "")
    return when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp") -> VeloIcons.Image
        entry.kind == SniffMediaKind.AUDIO -> VeloIcons.Audio
        entry.kind == SniffMediaKind.ARCHIVE_OR_DOC -> VeloIcons.Folder
        else -> VeloIcons.Video
    }
}

/** Reads the first bytes before queuing. Returns null when the link really is the file, else why not. */
internal fun preflight(url: String, referer: String, userAgent: String, cookie: String, ar: Boolean): String? {
    if (!url.startsWith("http")) {
        return if (ar) "هذا المحتوى يعمل داخل الصفحة فقط ولا يمكن حفظه" else "This plays only inside the page and can’t be saved"
    }
    val query = url.substringAfter('?', "")
    if (query.split('&').any { it.startsWith("range=") || it.startsWith("bytestart=") }) {
        return if (ar) "هذه قطعة من الفيديو فقط. جرّب زر تحميل الصفحة إن وُجد" else "This is only a piece of the video. Try the page download button if shown"
    }
    var connection: HttpURLConnection? = null
    return try {
        val c = URL(url).openConnection() as HttpURLConnection
        connection = c
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Range", "bytes=0-1023")
        if (referer.isNotBlank()) c.setRequestProperty("Referer", referer)
        if (userAgent.isNotBlank()) c.setRequestProperty("User-Agent", userAgent)
        if (cookie.isNotBlank()) c.setRequestProperty("Cookie", cookie)
        when {
            c.responseCode !in 200..299 ->
                if (ar) "الموقع رفض الرابط أو انتهت صلاحيته. أعد تحميل الصفحة" else "The site refused or the link expired. Reload the page"
            c.contentType.orEmpty().startsWith("text/html") ->
                if (ar) "هذا الرابط صفحة وليس الملف" else "This link is a web page, not the file"
            else -> null
        }
    } catch (e: java.io.IOException) {
        if (ar) "تعذّر الوصول للملف. تحقق من الإنترنت" else "Couldn’t reach the file. Check your internet"
    } finally {
        connection?.disconnect()
    }
}

/** Green 3D confirmation list modal showing every selected item with simple names. */
@Composable
internal fun ConfirmCaptureDialog(
    entries: List<CapturedBrowserMedia>,
    onConfirm: () -> Unit,
    onClose: () -> Unit
) {
    val ar = isArabicUi()
    val colors = VeloDS.colors
    val cardShape = RoundedCornerShape(22.dp)
    val lipColor = if (colors.isDark) lerp(colors.hairline, Color.Black, 0.45f) else lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    val maxShown = 20
    val shown = remember(entries) { entries.take(maxShown) }
    val extra = (entries.size - shown.size).coerceAtLeast(0)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(enabled = true) { onClose() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(cardShape)
                .background(lipColor)
                .padding(bottom = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(colors.surfaceHigh)
                    .border(1.5.dp, colors.hairline, cardShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .veloIdleFloat(enabled = true, amplitudeDp = 1.4f, periodMs = 2800)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrowserMarkerGreenLip)
                            .padding(bottom = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BrowserMarkerGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VeloIcons.Capture,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (entries.size > 1) {
                                if (ar) "تحميل (${entries.size})؟" else "Download (${entries.size})?"
                            } else {
                                if (ar) "تحميل؟" else "Download?"
                            },
                            style = VeloDS.type.headline.copy(fontSize = 18.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (ar) "راجع القائمة قبل البدء" else "Review items before starting",
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shown.forEachIndexed { idx, entry ->
                        val rowShape = RoundedCornerShape(14.dp)
                        val rowLip = if (colors.isDark) BrowserMarkerGreenLip.copy(alpha = 0.45f) else BrowserMarkerGreenLip.copy(alpha = 0.30f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(rowLip)
                                .padding(bottom = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(colors.surface)
                                    .border(1.dp, BrowserMarkerGreen.copy(alpha = 0.35f), rowShape)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BrowserMarkerGreen.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = simpleMediaIcon(entry),
                                        contentDescription = null,
                                        tint = BrowserMarkerGreenLip,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Text(
                                    text = simpleName(entry, ar),
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (shown.size > 1) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                        color = BrowserMarkerGreenLip
                                    )
                                }
                            }
                        }
                    }
                    if (extra > 0) {
                        Text(
                            text = if (ar) "+$extra عناصر إضافية" else "+$extra more items",
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VeloButton(
                        text = if (ar) "إلغاء" else "Cancel",
                        variant = VeloButtonVariant.Secondary,
                        compact = true,
                        onClick = onClose,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_confirm_cancel_button")
                    )
                    VeloButton(
                        text = if (ar) "تحميل" else "Download",
                        leadingIcon = VeloIcons.Capture,
                        variant = VeloButtonVariant.Primary,
                        accentColor = BrowserMarkerGreen,
                        compact = true,
                        onClick = onConfirm,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("browser_confirm_download_button")
                    )
                }
            }
        }
    }
}

/** Slim 3D address bar that selects the whole link when tapped. */
@Composable
internal fun UrlField(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    if (field.text != value) field = TextFieldValue(value)
    LaunchedEffect(focused) {
        if (focused) {
            delay(80)
            field = field.copy(selection = TextRange(0, field.text.length))
        }
    }
    val browserAccent = VeloDS.sections.browser.primary
    val borderColor by animateColorAsState(
        targetValue = if (focused) browserAccent else colors.hairline,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "url_border"
    )
    val lipColor = if (focused) veloLipColor(browserAccent, colors.isDark).copy(alpha = 0.7f)
    else if (colors.isDark) lerp(colors.hairline, Color.Black, 0.35f)
    else lerp(colors.hairline, Color(0xFF94A3B8), 0.28f)
    val shape = RoundedCornerShape(14.dp)

    val goInteraction = remember { MutableInteractionSource() }
    val goPressed by goInteraction.collectIsPressedAsState()
    val goOffsetY by animateDpAsState(
        targetValue = if (goPressed && !reduceMotion) 2.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "url_go_y"
    )

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(lipColor)
            .padding(bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(colors.surfaceLow)
                .border(1.5.dp, borderColor, shape)
                .padding(start = 10.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = VeloIcons.Public,
                contentDescription = null,
                tint = if (focused) browserAccent else colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            BasicTextField(
                value = field,
                onValueChange = {
                    field = it
                    onValueChange(it.text)
                },
                singleLine = true,
                textStyle = VeloDS.type.body.copy(
                    fontSize = 13.5.sp,
                    color = colors.textPrimary,
                    textDirection = TextDirection.Ltr
                ),
                cursorBrush = SolidColor(browserAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = {
                    haptics.tap()
                    onGo()
                }),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused }
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .veloPressScale(goInteraction, enabled = true, pressedScale = 0.92f)
                    .clickable(
                        interactionSource = goInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.tap()
                            onGo()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(veloLipColor(browserAccent, false))
                        .padding(bottom = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(y = goOffsetY)
                            .clip(RoundedCornerShape(10.dp))
                            .background(browserAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.ArrowForward,
                            contentDescription = "Go",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Slim 3D tactile icon button with full 48.dp touch target and gentle optional idle motion. */
@Composable
internal fun BrowserIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color? = null,
    filled: Boolean = false,
    idleFloat: Boolean = false,
    visualSize: Dp = 36.dp
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(12.dp)
    val lipHeight = if (enabled) 2.5.dp else 0.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "browser_icon_y"
    )
    val resolvedAccent = accentColor ?: colors.textPrimary
    val bgColor = when {
        !enabled -> colors.surfaceLow.copy(alpha = 0.65f)
        filled -> resolvedAccent
        else -> colors.surface
    }
    val lipColor = when {
        !enabled -> Color.Transparent
        filled -> veloLipColor(resolvedAccent, false)
        colors.isDark -> lerp(colors.hairline, Color.Black, 0.35f)
        else -> lerp(colors.hairline, Color(0xFF94A3B8), 0.32f)
    }
    val iconColor = when {
        !enabled -> colors.textMuted
        filled && resolvedAccent.luminance() > 0.6f -> Color(0xFF0F172A)
        filled -> Color.White
        accentColor != null -> accentColor
        else -> colors.textPrimary
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .veloIdleFloat(enabled = idleFloat && enabled && !pressed, amplitudeDp = 1.2f, periodMs = 2800)
            .veloPressScale(interactionSource, enabled = enabled, pressedScale = 0.93f)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(shape)
                .background(lipColor)
                .padding(bottom = lipHeight)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = pressOffsetY)
                    .clip(shape)
                    .background(bgColor)
                    .then(
                        if (filled && enabled) {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = Offset(size.width * 0.12f, 2.dp.toPx()),
                                    size = Size(size.width * 0.76f, 2.dp.toPx()),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        } else Modifier.border(1.25.dp, colors.hairline, shape)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/** Slim 3D pill toggle/action used in the compact browser utility strip and bottom bar. */
@Composable
internal fun BrowserPillAction(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    idleBreath: Boolean = false
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(VeloRadii.pill)
    val lipHeight = 2.5.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "browser_pill_y"
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) accentColor else colors.surface,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "browser_pill_bg"
    )
    val lipColor by animateColorAsState(
        targetValue = if (active) veloLipColor(accentColor, false)
        else if (colors.isDark) lerp(colors.hairline, Color.Black, 0.35f)
        else lerp(colors.hairline, Color(0xFF94A3B8), 0.30f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "browser_pill_lip"
    )
    val contentColor = if (active) {
        if (accentColor.luminance() > 0.6f) Color(0xFF0F172A) else Color.White
    } else colors.textPrimary

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { selected = active }
            .veloIdleBreath(enabled = idleBreath && active && !pressed, amplitude = 0.015f, periodMs = 2800)
            .veloPressScale(interactionSource, enabled = true, pressedScale = 0.95f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(lipColor)
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center,
            propagateMinConstraints = true
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .offset(y = pressOffsetY)
                    .clip(shape)
                    .background(bgColor)
                    .then(
                        if (active) {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.20f),
                                    topLeft = Offset(size.width * 0.08f, 2.dp.toPx()),
                                    size = Size(size.width * 0.84f, 2.dp.toPx()),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        } else Modifier.border(1.25.dp, colors.hairline, shape)
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) contentColor else accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = VeloDS.type.caption.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
