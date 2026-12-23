package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.remember
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.engine.QualityOption
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.qualityLabel
import com.mediaarchiver.ui.components.VeloBrandHeader
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloDropdownField
import com.mediaarchiver.ui.designsystem.VeloDropdownOption
import com.mediaarchiver.ui.designsystem.VeloGoogleRingPill
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.designsystem.veloStaggeredAppear
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureEffect
import com.mediaarchiver.ui.viewmodel.CaptureUiState
import com.mediaarchiver.ui.viewmodel.CaptureViewModel
import com.mediaarchiver.ui.viewmodel.InspectUi

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    state: CaptureUiState,
    viewModel: CaptureViewModel,
    isActiveDownloading: Boolean,
    activeCount: Int,
    driveAccountEmail: String = "",
    driveAccountName: String = "",
    driveAccountAvatarUrl: String = "",
    onOpenGoogleSignIn: () -> Unit = {},
    onToggleLanguageQuick: () -> Unit,
    onDownloadStarted: (Boolean) -> Unit,
    onShowMessage: (String, Boolean) -> Unit,
    onNavigateToAccounts: () -> Unit = {},
    onOpenBrowser: (String) -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val localizedContext = LocalLocalizedContext.current
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val homePalette = VeloDS.sections.homeCapture

    var showAdvancedSheet by rememberSaveable { mutableStateOf(false) }
    var showUniversalAdvancedSheet by rememberSaveable { mutableStateOf(false) }
    var showSubscribeDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val text = clipboard.getText()?.text
        viewModel.checkClipboardCandidate(text)
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CaptureEffect.ShowFeedback -> {
                    val msg = when {
                        effect.key == "invalid_url" -> localizedContext.getString(R.string.status_invalid_url)
                        effect.key == "check_clip" -> localizedContext.getString(R.string.status_check_clip)
                        effect.key == "shared" -> localizedContext.getString(R.string.status_shared_received)
                        effect.key == "queued_one" -> localizedContext.getString(R.string.status_added_to_queue)
                        effect.key == "subscribed" -> localizedContext.getString(R.string.sub_added_toast)
                        effect.key == "batch_all_duplicates" -> localizedContext.getString(R.string.capture_batch_all_duplicates)
                        effect.key.startsWith("queued_batch:") -> {
                            val c = effect.key.substringAfter(":").toIntOrNull() ?: 0
                            localizedContext.getString(R.string.status_playlist_queued, c)
                        }
                        else -> ""
                    }
                    if (msg.isNotBlank()) {
                        onShowMessage(msg, effect.isError)
                    }
                }
                is CaptureEffect.DownloadEnqueued -> {
                    onDownloadStarted(effect.goToQueue)
                }
            }
        }
    }

    val info = (state.inspect as? InspectUi.Ready)?.info
    val durationSec = info?.durationSec ?: 0
    val clipCheck = viewModel.validateClip(durationSec)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            // Scrollable Focused Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                val isArabicUi = localizedContext.resources.configuration.locales[0]?.language == "ar"
                val isGoogleSignedIn = driveAccountEmail.isNotBlank()
                val googleLabel = when {
                    isGoogleSignedIn -> driveAccountName.ifBlank { driveAccountEmail.substringBefore('@') }
                    isArabicUi -> "دخول بجوجل"
                    else -> "Sign in"
                }

                // Clean top header: Velo logo on start side, ringed Google pill on EXACT opposite side (mirrors RTL/LTR)
                VeloBrandHeader(
                    isActiveDownloading = isActiveDownloading,
                    activeCount = activeCount,
                    greetingText = if (isArabicUi) "أهلاً بك" else "Welcome back",
                    modifier = Modifier.fillMaxWidth(),
                    trailingContent = {
                        VeloGoogleRingPill(
                            isSignedIn = isGoogleSignedIn,
                            displayLabel = googleLabel,
                            avatarUrl = driveAccountAvatarUrl,
                            onClick = onOpenGoogleSignIn,
                            testTag = "home_google_signin_pill"
                        )
                    }
                )

                // Hero greeting title + compact utility pills (Search & AR/EN)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isArabicUi) "ماذا تريد أن تحمّل اليوم؟" else "What would you like to download?",
                            style = VeloDS.type.display.copy(
                                fontSize = 21.sp,
                                lineHeight = 28.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isArabicUi) "الصق الرابط ودع الباقي علينا" else "Paste the link and let us handle the rest",
                            style = VeloDS.type.body,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TactileUtilityIconButton(
                            icon = VeloIcons.Search,
                            contentDescription = if (isArabicUi) "بحث سريع" else "Quick search",
                            onClick = onOpenGlobalSearch,
                            testTag = "home_quick_search_button"
                        )
                        TactileLanguagePill(
                            label = if (isArabicUi) "EN" else "عربي",
                            onClick = onToggleLanguageQuick,
                            testTag = "home_quick_lang_button"
                        )
                    }
                }

                AnimatedVisibility(visible = state.clipboardCandidate != null) {
                    state.clipboardCandidate?.let { candidate ->
                        ClipboardSuggestionBanner(
                            candidate = candidate,
                            onAccept = viewModel::acceptClipboardCandidate,
                            onDismiss = viewModel::dismissClipboardCandidate
                        )
                    }
                }

                // Hero Pure Velo Teal 3D Gradient Paste Card (#00CDBE -> #009E8C, lip #007A6F)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF007A6F))
                        .padding(bottom = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(Color(0xFF00CDBE), Color(0xFF009E8C))
                                )
                            )
                            .padding(VeloSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                    ) {
                        Text(
                            text = if (isArabicUi) "الصق الرابط هنا" else "Paste link here",
                            style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isArabicUi) "انسخ رابط أي فيديو أو صورة والصقه هنا." else "Copy any video or image link and paste it here.",
                            style = VeloDS.type.caption,
                            color = Color.White.copy(alpha = 0.94f)
                        )

                        // White tactile 3D pill input container with accessible 48dp 3D Paste button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFD7E6E4))
                                .padding(bottom = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (state.urlInput.isEmpty()) {
                                Text(
                                    text = if (isArabicUi) "https://..." else "https://...",
                                    style = VeloDS.type.monoTabular,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = state.urlInput,
                                onValueChange = viewModel::onUrlChanged,
                                singleLine = true,
                                textStyle = VeloDS.type.monoTabular.copy(
                                    color = Color(0xFF14181F),
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(homePalette.gradientEnd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                                    .testTag("url_input_field")
                            )
                        }

                        if (state.urlInput.isNotEmpty()) {
                            val clearInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .veloPressScale(clearInteraction)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = clearInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) {
                                        haptics.tick()
                                        viewModel.clearUrl()
                                    }
                                    .testTag("clear_url_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Close,
                                    contentDescription = str(R.string.action_clear),
                                    tint = Color(0xFF566070),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        val pasteInteraction = remember { MutableInteractionSource() }
                        val pastePressed by pasteInteraction.collectIsPressedAsState()
                        val pasteOffsetY by animateDpAsState(
                            targetValue = if (pastePressed && !VeloDS.reduceMotion) 3.dp else 0.dp,
                            animationSpec = VeloMotion.bouncySpring(VeloDS.reduceMotion),
                            label = "paste_btn_y"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .veloPressScale(pasteInteraction, pressedScale = 0.96f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF094E49))
                                .clickable(
                                    interactionSource = pasteInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    val pasted = clipboard.getText()?.text?.trim()
                                    if (pasted.isNullOrBlank()) {
                                        haptics.warning()
                                        onShowMessage(
                                            if (isArabicUi) "الحافظة فارغة — انسخ رابطاً أولاً"
                                            else "Clipboard is empty — copy a link first",
                                            true
                                        )
                                    } else {
                                        haptics.confirm()
                                        viewModel.onUrlChanged(pasted)
                                    }
                                }
                                .padding(bottom = 3.dp)
                                .testTag("paste_url_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .offset(y = pasteOffsetY)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0F766E))
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Paste,
                                    contentDescription = str(R.string.action_paste),
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (isArabicUi) "لصق" else "Paste",
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    }

                    if (state.urlInput.isNotBlank() &&
                        state.inspect !is InspectUi.DirectReady &&
                        state.inspect !is InspectUi.TorrentReady
                    ) Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.urlInput.isNotBlank() &&
                            state.inspect !is InspectUi.DirectReady &&
                            state.inspect !is InspectUi.TorrentReady
                        ) {
                            val directInteraction = remember { MutableInteractionSource() }
                            val directPressed by directInteraction.collectIsPressedAsState()
                            val directOffsetY by animateDpAsState(
                                targetValue = if (directPressed && !VeloDS.reduceMotion) 2.5.dp else 0.dp,
                                animationSpec = VeloMotion.bouncySpring(VeloDS.reduceMotion),
                                label = "direct_btn_y"
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .veloPressScale(directInteraction, pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(VeloRadii.pill))
                                    .background(Color(0xFF065F58))
                                    .clickable(
                                        interactionSource = directInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) {
                                        haptics.tap()
                                        viewModel.forceDirectDownload()
                                    }
                                    .padding(bottom = 2.5.dp)
                                    .testTag("force_direct_download_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .offset(y = directOffsetY)
                                        .clip(RoundedCornerShape(VeloRadii.pill))
                                        .background(Color(0xFF0D9488))
                                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(VeloRadii.pill))
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.Bolt,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = str(R.string.action_force_direct),
                                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                }

                if (state.urlInput.isBlank() && state.inspect is InspectUi.Idle) {
                    Text(
                        text = if (isArabicUi) "ابدأ بسرعة" else "Quick start",
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeQuickCard(if (isArabicUi) "تحميلاتي" else "Downloads", VeloIcons.Queue, VeloDS.sections.downloads, if (activeCount > 0) (if (isArabicUi) "$activeCount نشط الآن" else "$activeCount active now") else null, onOpenDownloads, Modifier.weight(1f).veloStaggeredAppear(0, VeloDS.reduceMotion))
                        HomeQuickCard(if (isArabicUi) "مكتبتي" else "Library", VeloIcons.Library, VeloDS.sections.library, if (isArabicUi) "جميع ملفاتك هنا" else "All your files", onOpenLibrary, Modifier.weight(1f).veloStaggeredAppear(1, VeloDS.reduceMotion))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeQuickCard(if (isArabicUi) "المتصفح" else "Browser", VeloIcons.Public, VeloDS.sections.browser, if (isArabicUi) "تصفّح وحمّل" else "Browse & download", { onOpenBrowser("https://google.com") }, Modifier.weight(1f).veloStaggeredAppear(2, VeloDS.reduceMotion))
                        HomeQuickCard(if (isArabicUi) "الأدوات" else "Tools", VeloIcons.Fix, VeloDS.sections.tools, if (isArabicUi) "قص وتحويل وضغط" else "Trim, convert, compress", onOpenTools, Modifier.weight(1f).veloStaggeredAppear(3, VeloDS.reduceMotion))
                    }
                }


                if (state.urlInput.isNotBlank()) {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        neonBorder = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CategoryOverrideStrip(
                            detectedCategory = state.detectedCategory,
                            manualOverride = state.manualCategoryOverride,
                            onSelectOverride = viewModel::setCategoryOverride
                        )

                        val isNonYtFlow = state.inspect is InspectUi.DirectReady ||
                            state.inspect is InspectUi.PageMediaReady ||
                            state.inspect is InspectUi.TorrentReady
                        if (!isNonYtFlow) {
                            Spacer(modifier = Modifier.height(VeloSpacing.sm))
                            VeloSegmentedControl(
                                items = listOf(
                                    VeloSegmentItem(false, str(R.string.mode_video), "mode_video_chip"),
                                    VeloSegmentItem(true, str(R.string.mode_audio), "mode_audio_chip")
                                ),
                                selected = state.audioOnly,
                                onSelect = viewModel::setAudioOnly
                            )
                        }
                    }
                }

                if (state.batchUrls.size > 1) {
                    BatchLinksBanner(
                        count = state.batchUrls.size,
                        onQueueAll = { viewModel.enqueueBatchLinks(prioritize = false) }
                    )
                }

                // Inspection State Area (NO CaptureRecentsCard and NO middle Google sign-in card on Home)
                when (val inspect = state.inspect) {
                    is InspectUi.Idle -> {
                        // Clean focused Home: hero teal card + live stats + quick profiles only
                    }

                    is InspectUi.Loading -> {
                        CaptureSkeletonCard(earlyMeta = state.earlyMeta)
                    }

                    is InspectUi.Failed -> {
                        VeloBentoCard(
                            tone = VeloCardTone.Low,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Warning,
                                    contentDescription = null,
                                    tint = colors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = str(R.string.inspect_failed_fallback, state.selectedHeight),
                                    style = VeloDS.type.body,
                                    color = colors.warning
                                )
                            }
                            if (inspect.reason.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = inspect.reason,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                            ) {
                                VeloButton(
                                    text = str(R.string.action_force_direct),
                                    leadingIcon = VeloIcons.Bolt,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = viewModel::forceDirectDownload,
                                    modifier = Modifier.weight(1f)
                                )
                                VeloButton(
                                    text = str(R.string.action_webview_sniffer),
                                    leadingIcon = VeloIcons.Public,
                                    variant = VeloButtonVariant.Secondary,
                                    onClick = {
                                        viewModel.dismissSnifferPrompt()
                                        onOpenBrowser(com.mediaarchiver.engine.cleanUrl(state.urlInput) ?: "https://google.com")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (inspect.traceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = inspect.traceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(inspect.traceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.Ready -> {
                        MediaPreviewBentoCard(info = inspect.info)

                        if (inspect.info.isPlaylist) {
                            PlaylistSelectionBentoCard(
                                info = inspect.info,
                                selectedIds = state.selectedPlaylistIds,
                                perVideoMode = state.playlistPerVideoMode,
                                itemQualities = state.playlistItemQualities,
                                globalHeight = state.selectedHeight,
                                globalAudioOnly = state.audioOnly,
                                audioFormatLabel = state.audioFormat.label,
                                onSetPerVideoMode = viewModel::setPlaylistPerVideoMode,
                                onSetItemQuality = viewModel::setPlaylistItemQuality,
                                onToggle = viewModel::togglePlaylistItem,
                                onSelectAll = viewModel::selectAllPlaylist,
                                onSubscribe = { showSubscribeDialog = true }
                            )
                        }
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.DirectReady -> {
                        DirectFilePreviewBentoCard(
                            file = inspect.file,
                            selectedCategory = state.manualCategoryOverride ?: state.detectedCategory
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.PageMediaReady -> {
                        PageMediaPickerBentoCard(
                            state = inspect,
                            onToggleItem = viewModel::toggleScrapedItem,
                            onToggleShowSmallIcons = viewModel::toggleShowSmallIcons,
                            onSelectAll = viewModel::selectAllScraped
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }

                    is InspectUi.TorrentReady -> {
                        TorrentInspectCard(
                            state = inspect,
                            onToggleFile = viewModel::toggleTorrentFile,
                            onSelectAll = viewModel::selectAllTorrentFiles,
                            onToggleSequential = viewModel::setTorrentSequential
                        )
                        if (state.currentTraceReport.isNotBlank()) {
                            ResolutionTraceCard(
                                traceReport = state.currentTraceReport,
                                onCopyTrace = {
                                    clipboard.setText(AnnotatedString(state.currentTraceReport))
                                    onShowMessage(localizedContext.getString(R.string.copied_to_clipboard), false)
                                }
                            )
                        }
                    }
                }

                // Inline icon-only Advanced Options (start) & Advanced Request (end) right below/on each preview card
                val showPreviewCornerIcons = state.urlInput.isNotBlank() && (
                    state.inspect is InspectUi.Ready ||
                        state.inspect is InspectUi.DirectReady ||
                        state.inspect is InspectUi.PageMediaReady ||
                        state.inspect is InspectUi.TorrentReady ||
                        state.inspect is InspectUi.Loading
                    )
                val isYtDlpPreview = state.inspect !is InspectUi.DirectReady &&
                    state.inspect !is InspectUi.PageMediaReady &&
                    state.inspect !is InspectUi.TorrentReady
                if (showPreviewCornerIcons) {
                    val hasCustomReq = state.customHeadersInput.isNotBlank() ||
                        state.refererInput.isNotBlank() ||
                        state.mirrorsInput.isNotBlank() ||
                        state.expectedChecksumInput.isNotBlank() ||
                        state.selectedAccountDomain.isNotBlank()
                    val hasAdvOpts = state.clipEnabled ||
                        state.selectedSubtitleLang != null ||
                        state.scheduledDelayMinutes > 0 ||
                        state.requireCharging ||
                        state.taskSpeedLimitKbps > 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isYtDlpPreview) {
                            CapturePreviewCornerIconButton(
                                icon = VeloIcons.Tune,
                                contentDesc = str(R.string.capture_advanced_title),
                                active = hasAdvOpts,
                                onClick = { showAdvancedSheet = true },
                                modifier = Modifier.testTag("capture_advanced_sheet_button")
                            )
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                        CapturePreviewCornerIconButton(
                            icon = VeloIcons.Privacy,
                            contentDesc = str(R.string.universal_advanced_title),
                            active = hasCustomReq,
                            onClick = { showUniversalAdvancedSheet = true },
                            modifier = Modifier.testTag("capture_universal_advanced_button")
                        )
                    }
                }

                if (state.inspect is InspectUi.Ready ||
                    state.inspect is InspectUi.DirectReady ||
                    state.inspect is InspectUi.PageMediaReady
                ) {
                    InlineFilenameTemplateStrip(
                        templateValue = state.taskFilenameTemplate,
                        onTemplateChange = viewModel::onTaskFilenameTemplateChange
                    )
                }

                // Smart Quality Recommendation Banner
                val isYtDlpFlow = state.inspect !is InspectUi.DirectReady &&
                    state.inspect !is InspectUi.PageMediaReady &&
                    state.inspect !is InspectUi.TorrentReady
                if (isYtDlpFlow && !state.audioOnly && state.smartAdvice != null) {
                    SmartQualityBanner(
                        advice = state.smartAdvice,
                        selectedHeight = state.selectedHeight,
                        onApply = viewModel::applySmartRecommendation
                    )
                }

                // Quality / Audio Format Card (compact 3D dropdown — zero chip wrapping/scrolling)
                if (isYtDlpFlow && state.audioOnly) {
                    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                        VeloDropdownField(
                            label = str(R.string.audio_format_title),
                            options = AudioFormat.entries.map { fmt ->
                                val sizeHint = if (info != null && info.audioBytes > 0 && fmt == AudioFormat.M4A) {
                                    " • ${formatBytes(info.audioBytes)}"
                                } else ""
                                VeloDropdownOption(fmt, fmt.label + sizeHint)
                            },
                            selected = state.audioFormat,
                            onSelect = viewModel::setAudioFormat,
                            testTag = "audio_fmt_dropdown"
                        )
                    }
                } else if (isYtDlpFlow && info != null && !(info.isPlaylist && state.playlistPerVideoMode)) {
                    VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                        val displayQualities = if (info.qualities.isNotEmpty()) {
                            info.qualities
                        } else if (info.isPlaylist) {
                            listOf(2160, 1440, 1080, 720, 480, 360).map { QualityOption(height = it) }
                        } else {
                            emptyList()
                        }
                        if (displayQualities.isEmpty()) {
                            Text(
                                text = str(R.string.no_video_qualities),
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                        } else {
                            val currentSelected = displayQualities.firstOrNull { q ->
                                if (state.selectedQualityUrl.isNotBlank() && q.streamUrl.isNotBlank()) {
                                    state.selectedQualityUrl == q.streamUrl
                                } else {
                                    state.selectedHeight == q.height
                                }
                            } ?: displayQualities.first()
                            VeloDropdownField(
                                label = if (info.isPlaylist) str(R.string.playlist_global_quality_title)
                                else str(R.string.quality_title),
                                options = displayQualities.map { q ->
                                    val sizeHint = if (q.bytes > 0) " • ${formatBytes(q.bytes)}" else ""
                                    VeloDropdownOption(q, qualityLabel(q) + sizeHint)
                                },
                                selected = currentSelected,
                                onSelect = viewModel::selectQuality,
                                testTag = "capture_quality_dropdown"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            // Sticky Thumb-Zone Action Bar
            val isPlaylist = info?.isPlaylist == true
            val playlistCount = state.selectedPlaylistIds.size
            val pageMedia = state.inspect as? InspectUi.PageMediaReady
            val pageSelectedCount = pageMedia?.selectedUrls?.size ?: 0
            val torrentReady = state.inspect as? InspectUi.TorrentReady
            val torrentSelectedCount = torrentReady?.selectedIndices?.size ?: 0
            val actionEnabled = state.urlInput.isNotBlank() &&
                (!isPlaylist || playlistCount > 0) &&
                (pageMedia == null || pageSelectedCount > 0) &&
                (torrentReady == null || torrentSelectedCount > 0)

            if (state.urlInput.isNotBlank()) Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(colors.hairline.copy(alpha = 0.6f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    if (torrentReady != null) {
                        VeloButton(
                            text = str(R.string.torrent_download_selected, torrentSelectedCount),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                                .testTag("download_torrent_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("queue_torrent_button")
                        )
                    } else if (pageMedia != null) {
                        VeloButton(
                            text = str(R.string.capture_page_download_selected, pageSelectedCount),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                                .testTag("download_scraped_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("queue_scraped_button")
                        )
                    } else if (isPlaylist) {
                        VeloButton(
                            text = str(R.string.action_add_playlist_to_queue, playlistCount),
                            leadingIcon = VeloIcons.Playlist,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            fillWidth = true,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier.testTag("queue_playlist_button")
                        )
                    } else if (state.batchUrls.size > 1) {
                        VeloButton(
                            text = str(R.string.capture_queue_all_btn, state.batchUrls.size),
                            leadingIcon = VeloIcons.Playlist,
                            variant = VeloButtonVariant.Primary,
                            fillWidth = true,
                            onClick = { viewModel.enqueueBatchLinks(prioritize = true) },
                            modifier = Modifier.testTag("download_batch_button")
                        )
                    } else {
                        VeloButton(
                            text = str(R.string.action_download_now),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = true) },
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                                .testTag("download_now_button")
                        )
                        VeloButton(
                            text = str(R.string.action_add_to_queue),
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            enabled = actionEnabled,
                            onClick = { viewModel.submitDownload(prioritize = false) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("add_to_queue_button")
                        )
                    }
                }
            }
        }
    }

    CaptureAdvancedSheet(
        visible = showAdvancedSheet,
        info = info,
        audioOnly = state.audioOnly,
        audioFormat = state.audioFormat,
        videoContainer = state.videoContainer,
        audioBitrateKbps = state.audioBitrateKbps,
        embedArtwork = state.embedArtwork,
        selectedSubtitleLang = state.selectedSubtitleLang,
        clipEnabled = state.clipEnabled,
        fromText = state.fromText,
        toText = state.toText,
        extraClips = state.extraClips,
        clipCheck = clipCheck,
        taskFilenameTemplate = state.taskFilenameTemplate,
        taskSpeedLimitKbps = state.taskSpeedLimitKbps,
        scheduledDelayMinutes = state.scheduledDelayMinutes,
        requireCharging = state.requireCharging,
        onSelectSubtitle = viewModel::setSelectedSubtitle,
        onSetClipEnabled = viewModel::setClipEnabled,
        onClipRangeChange = viewModel::onClipRangeSliderChange,
        onFromChange = viewModel::onFromTextChanged,
        onToChange = viewModel::onToTextChanged,
        onSetVideoContainer = viewModel::setVideoContainer,
        onSetAudioBitrate = viewModel::setAudioBitrateKbps,
        onSetEmbedArtwork = viewModel::setEmbedArtwork,
        onAddExtraClip = { viewModel.addCurrentRangeAsExtraClip(durationSec) },
        onRemoveExtraClip = viewModel::removeExtraClip,
        onSelectChapter = viewModel::selectChapterForClip,
        onFilenameTemplateChange = viewModel::onTaskFilenameTemplateChange,
        onSetSpeedLimit = viewModel::setTaskSpeedLimitKbps,
        onSetScheduledDelay = viewModel::setScheduledDelayMinutes,
        onSetRequireCharging = viewModel::setRequireCharging,
        onDismiss = { showAdvancedSheet = false }
    )

    VeloBottomSheet(
        visible = showUniversalAdvancedSheet,
        onDismiss = { showUniversalAdvancedSheet = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            UniversalAdvancedOptionsCard(
                state = state,
                onUpdateAdvanced = { referer, headers, user, pass, mirrors, checksum, domain ->
                    viewModel.updateAdvancedOptions(
                        referer = referer,
                        customHeaders = headers,
                        basicAuthUser = user,
                        basicAuthPass = pass,
                        mirrors = mirrors,
                        expectedChecksum = checksum,
                        selectedAccountDomain = domain
                    )
                },
                onNavigateToAccounts = {
                    showUniversalAdvancedSheet = false
                    onNavigateToAccounts()
                }
            )
            VeloButton(
                text = str(R.string.action_close),
                variant = VeloButtonVariant.Ghost,
                fillWidth = true,
                onClick = { showUniversalAdvancedSheet = false }
            )
        }
    }

    SubscribeFeedDialog(
        visible = showSubscribeDialog,
        feedTitle = info?.title ?: "",
        defaultAudioOnly = state.audioOnly,
        onConfirm = viewModel::subscribeToCurrentFeed,
        onDismiss = { showSubscribeDialog = false }
    )

    val confirm = state.pendingConfirm
    val confirmSizeText = if (confirm != null && confirm.estimatedBytes > 0) {
        "≈ ${formatBytes(confirm.estimatedBytes)}"
    } else {
        str(R.string.confirm_download_unknown_size)
    }

    VeloDialog(
        visible = confirm != null,
        onDismiss = viewModel::dismissPendingDownload,
        title = str(R.string.confirm_download_title),
        confirmLabel = str(R.string.action_start),
        onConfirm = viewModel::confirmPendingDownload,
        dismissLabel = str(R.string.action_cancel)
    ) {
        if (confirm != null) {
            Text(
                text = str(R.string.confirm_download_type, confirm.summaryType),
                style = VeloDS.type.body,
                color = colors.textPrimary
            )
            Text(
                text = str(R.string.confirm_download_size, confirmSizeText),
                style = VeloDS.type.monoTabular,
                color = colors.accent
            )
            if (confirm.clipStart >= 0 && confirm.clipEnd > confirm.clipStart) {
                Text(
                    text = str(
                        R.string.confirm_download_clip,
                        formatTime(confirm.clipStart),
                        formatTime(confirm.clipEnd)
                    ),
                    style = VeloDS.type.monoTabular,
                    color = colors.textSecondary
                )
            }
            if (confirm.estimatedBytes > 0) {
                Text(
                    text = str(R.string.confirm_download_note),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
        }
    }

    UniversalCaptureDialogs(
        state = state,
        onConfirmHttp = viewModel::confirmHttpWarning,
        onDismissHttp = viewModel::dismissHttpWarning,
        onConfirmApk = viewModel::confirmApkWarning,
        onDismissApk = viewModel::dismissApkWarning,
        onConfirmDuplicate = viewModel::confirmDuplicateDownload,
        onDismissDuplicate = viewModel::dismissDuplicateDownload,
        onDismissAuthPrompt = viewModel::dismissAuthPrompt,
        onNavigateToAccounts = onNavigateToAccounts,
        onOpenSniffer = { url ->
            viewModel.dismissSnifferPrompt()
            onOpenBrowser(com.mediaarchiver.engine.cleanUrl(url) ?: "https://google.com")
        },
        onDismissSnifferPrompt = viewModel::dismissSnifferPrompt,
        onForceDirect = viewModel::forceDirectDownload
    )
}

@Composable
private fun TactileUtilityIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 2.5.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "util_icon_y"
    )
    val lip = if (colors.isDark) Color(0xFF0E1626) else Color(0xFFCBD5E1)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(lip)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = 2.5.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .offset(y = offsetY)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun TactileLanguagePill(
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 2.5.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "util_lang_y"
    )
    val lip = if (colors.isDark) Color(0xFF0E1626) else Color(0xFFCBD5E1)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(lip)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.tick()
                onClick()
            }
            .padding(bottom = 2.5.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .offset(y = offsetY)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                color = VeloDS.sections.homeCapture.labelColor(colors.isDark),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HomeQuickCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: com.mediaarchiver.ui.designsystem.VeloSectionPalette,
    liveValue: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    com.mediaarchiver.ui.designsystem.VeloGradientTileCard(
        title = title,
        subtitle = liveValue,
        icon = icon,
        gradientStart = palette.gradientStart,
        gradientEnd = palette.gradientEnd,
        horizontal = false,
        idlePhaseMs = (title.hashCode() and 0x7fffffff) % 1800,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
private fun CapturePreviewCornerIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 3.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "preview_corner_icon_y"
    )
    val shape = RoundedCornerShape(14.dp)
    val bg = if (active) colors.accent else colors.surface
    val lip = if (active) veloLipColor(colors.accent, false) else if (colors.isDark) Color(0xFF0E1626) else Color(0xFFCBD5E1)
    val tint = if (active) Color.White else colors.accent

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .veloPressScale(interaction, pressedScale = 0.94f)
            .clip(shape)
            .background(lip)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = lipHeight),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pressOffsetY)
                .clip(shape)
                .background(bg)
                .border(1.5.dp, if (active) colors.accent else colors.hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

