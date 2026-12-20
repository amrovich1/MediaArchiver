package com.mediaarchiver

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.DownloadPresetProfile
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.domain.EnqueueOutcome
import com.mediaarchiver.domain.EnqueueRequest
import com.mediaarchiver.engine.EarlyInspectMeta
import com.mediaarchiver.engine.InspectOutcome
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.extractAllUrls
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.VeloTheme
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.launch
import java.util.Locale

class QuickShareActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = VeloAppContainer.from(applicationContext)
        val settingsStore = container.settingsStore
        if (!settingsStore.isPreloaded()) {
            settingsStore.preloadBlocking(timeoutMs = 250L)
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val extractedUrls = extractIncomingUrls(intent)
        if (extractedUrls.isEmpty()) {
            Toast.makeText(this, getString(R.string.status_shared_no_url), Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setContent {
            val prefs by settingsStore.preferences.collectAsStateWithLifecycle(
                initialValue = settingsStore.getCachedOrDefault()
            )
            VeloTheme(
                language = prefs.language,
                themeMode = prefs.themeMode,
                reduceMotionPref = prefs.reduceMotion
            ) {
                QuickShareOverlayContent(
                    urls = extractedUrls,
                    container = container,
                    initialProfileId = prefs.selectedProfileId,
                    profiles = prefs.downloadPresetProfiles,
                    appLanguage = prefs.language,
                    onSelectProfile = { profileId ->
                        lifecycleScope.launch {
                            settingsStore.selectDownloadPresetProfile(profileId)
                        }
                    },
                    onOpenInVelo = {
                        val launchIntent = Intent(this@QuickShareActivity, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_SHARED_TEXT, extractedUrls.joinToString("\n"))
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(launchIntent)
                        finish()
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    private fun extractIncomingUrls(intent: Intent?): List<String> {
        if (intent == null) return emptyList()
        val rawParts = ArrayList<String>()
        intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.let { rawParts.add(it.toString()) }
        intent.dataString?.let { rawParts.add(it) }
        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.text?.let { rawParts.add(it.toString()) }
            }
        }
        return extractAllUrls(rawParts.joinToString("\n")).distinct()
    }
}

@Composable
private fun QuickShareOverlayContent(
    urls: List<String>,
    container: VeloAppContainer,
    initialProfileId: String,
    profiles: List<DownloadPresetProfile>,
    appLanguage: AppLanguage,
    onSelectProfile: (String) -> Unit,
    onOpenInVelo: () -> Unit,
    onClose: () -> Unit
) {
    val colors = VeloDS.colors
    val localizedContext = LocalLocalizedContext.current
    val scope = rememberCoroutineScope()
    val isBatch = urls.size > 1
    val primaryUrl = urls.first()

    var selectedProfileId by remember(initialProfileId) { mutableStateOf(initialProfileId) }
    val activeProfile = profiles.firstOrNull { it.id == selectedProfileId } ?: profiles.firstOrNull()

    var earlyMeta by remember { mutableStateOf<EarlyInspectMeta?>(null) }
    var inspectOutcome by remember { mutableStateOf<InspectOutcome?>(null) }
    var isInspecting by remember { mutableStateOf(!isBatch) }
    var filenameBase by remember { mutableStateOf("") }
    var userEditedName by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(primaryUrl, isBatch) {
        if (isBatch) return@LaunchedEffect
        isInspecting = true
        val res = container.inspectLinkUseCase(
            url = primaryUrl,
            customHeaders = emptyMap(),
            skipCookies = false,
            onEarlyMeta = { meta ->
                earlyMeta = meta
                if (!userEditedName && meta.title.isNotBlank() && filenameBase.isBlank()) {
                    filenameBase = meta.title
                }
            }
        )
        inspectOutcome = res.getOrNull()
        isInspecting = false
        val resolvedTitle = when (val out = inspectOutcome) {
            is InspectOutcome.YtDlpMedia -> out.info.title
            is InspectOutcome.DirectFile -> out.file.fileName.substringBeforeLast('.')
            is InspectOutcome.PageMedia -> out.page.pageTitle
            is InspectOutcome.TorrentMedia -> out.torrent.name
            null -> earlyMeta?.title.orEmpty()
        }
        if (!userEditedName && resolvedTitle.isNotBlank()) {
            filenameBase = resolvedTitle
        }
    }

    val isArabicUi = when (appLanguage) {
        AppLanguage.ARABIC -> true
        AppLanguage.ENGLISH -> false
        AppLanguage.SYSTEM -> Locale.getDefault().language.equals("ar", ignoreCase = true)
    }

    fun submitQuickDownload(prioritize: Boolean) {
        if (isSubmitting) return
        isSubmitting = true
        val prof = activeProfile
        val audioOnly = prof?.mediaType == MediaType.AUDIO
        val customTemplate = filenameBase.trim()

        scope.launch {
            if (isBatch) {
                val count = container.enqueueDownloadUseCase.enqueueMultipleLinks(
                    urls = urls,
                    audioOnly = audioOnly,
                    audioFormat = prof?.audioFormat ?: com.mediaarchiver.data.db.AudioFormat.M4A,
                    maxHeight = prof?.maxHeight ?: 720,
                    videoContainer = prof?.videoContainer ?: com.mediaarchiver.data.db.VideoContainer.MP4,
                    audioBitrateKbps = prof?.audioBitrateKbps ?: 192,
                    embedArtwork = true,
                    filenameTemplate = "",
                    speedLimitKbps = prof?.speedLimitKbps ?: 0,
                    requireCharging = false,
                    isPrivateVault = false,
                    incognitoMode = false
                )
                val msg = if (count > 0) localizedContext.getString(R.string.status_playlist_queued, count)
                else localizedContext.getString(R.string.status_invalid_url)
                Toast.makeText(localizedContext, msg, Toast.LENGTH_SHORT).show()
                onClose()
                return@launch
            }

            when (val out = inspectOutcome) {
                is InspectOutcome.DirectFile -> {
                    val outcome = container.enqueueDownloadUseCase.prepareOrEnqueueDirect(
                        file = out.file,
                        prioritize = prioritize,
                        confirmBeforeDownload = false,
                        filenameTemplate = customTemplate,
                        speedLimitKbps = prof?.speedLimitKbps ?: 0
                    )
                    if (outcome is EnqueueOutcome.Enqueued) {
                        Toast.makeText(localizedContext, localizedContext.getString(R.string.status_added_to_queue), Toast.LENGTH_SHORT).show()
                    }
                    onClose()
                }
                is InspectOutcome.PageMedia -> {
                    val chosen = out.page.items.filterNot { it.isSmallIcon }.ifEmpty { out.page.items }
                    val count = container.enqueueDownloadUseCase.enqueueScrapedItems(
                        page = out.page,
                        items = chosen,
                        prioritize = prioritize,
                        filenameTemplate = customTemplate,
                        speedLimitKbps = prof?.speedLimitKbps ?: 0
                    )
                    val msg = if (count > 1) localizedContext.getString(R.string.status_playlist_queued, count)
                    else localizedContext.getString(R.string.status_added_to_queue)
                    Toast.makeText(localizedContext, msg, Toast.LENGTH_SHORT).show()
                    onClose()
                }
                is InspectOutcome.TorrentMedia -> {
                    val indices = out.torrent.files.map { it.index }.toSet()
                    container.enqueueDownloadUseCase.enqueueTorrent(
                        torrent = out.torrent,
                        selectedFileIndices = indices,
                        sequential = false,
                        prioritize = prioritize,
                        speedLimitKbps = prof?.speedLimitKbps ?: 0
                    )
                    Toast.makeText(localizedContext, localizedContext.getString(R.string.status_added_to_queue), Toast.LENGTH_SHORT).show()
                    onClose()
                }
                else -> {
                    val info = (out as? InspectOutcome.YtDlpMedia)?.info
                    val req = EnqueueRequest(
                        rawUrl = cleanUrl(primaryUrl) ?: primaryUrl,
                        audioOnly = audioOnly,
                        audioFormat = prof?.audioFormat ?: com.mediaarchiver.data.db.AudioFormat.M4A,
                        selectedHeight = prof?.maxHeight ?: 720,
                        selectedSubtitleLang = null,
                        selectedPlaylistIds = info?.playlistEntries?.map { it.id }?.toSet().orEmpty(),
                        playlistPerVideoMode = false,
                        playlistItemQualities = emptyMap(),
                        clipEnabled = false,
                        fromText = "",
                        toText = "",
                        mediaInfo = info,
                        prioritize = prioritize,
                        confirmBeforeDownload = false,
                        videoContainer = prof?.videoContainer ?: com.mediaarchiver.data.db.VideoContainer.MP4,
                        audioBitrateKbps = prof?.audioBitrateKbps ?: 192,
                        embedArtwork = true,
                        filenameTemplate = customTemplate,
                        speedLimitKbps = prof?.speedLimitKbps ?: 0,
                        profileCategory = if (audioOnly) DownloadFileCategory.AUDIO else DownloadFileCategory.VIDEO
                    )
                    container.enqueueDownloadUseCase.prepareOrEnqueue(req)
                    Toast.makeText(localizedContext, localizedContext.getString(R.string.status_added_to_queue), Toast.LENGTH_SHORT).show()
                    onClose()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            )
    ) {
        VeloBentoCard(
            tone = VeloCardTone.Elevated,
            neonColor = colors.accent,
            contentPadding = PaddingValues(VeloSpacing.md),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(VeloSpacing.md)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("quick_share_overlay_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = VeloIcons.Bolt,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = str(R.string.share_overlay_title),
                        style = VeloDS.type.headline,
                        color = colors.textPrimary
                    )
                }
                val closeInteraction = remember { MutableInteractionSource() }
                val closePressed by closeInteraction.collectIsPressedAsState()
                val closePressOffset by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (closePressed) 2.5.dp else 0.dp,
                    animationSpec = com.mediaarchiver.ui.designsystem.VeloMotion.bouncySpring(VeloDS.reduceMotion),
                    label = "qs_close_press"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClick = onClose
                        )
                        .testTag("quick_share_close_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 40.dp)
                            .clip(CircleShape)
                            .background(colors.hairline.copy(alpha = 0.9f))
                            .padding(bottom = 2.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset(y = closePressOffset)
                                .clip(CircleShape)
                                .background(colors.surfaceHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VeloIcons.Close,
                                contentDescription = str(R.string.action_cancel),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(VeloSpacing.sm))

            if (isBatch) {
                Text(
                    text = str(R.string.share_batch_detected_fmt, urls.size),
                    style = VeloDS.type.title,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = urls.take(3).joinToString("\n"),
                    style = VeloDS.type.monoTabular,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val previewThumb = when (val out = inspectOutcome) {
                    is InspectOutcome.YtDlpMedia -> out.info.thumbnailUrl
                    is InspectOutcome.PageMedia -> out.page.items.firstOrNull { it.isImage && !it.isSmallIcon }?.previewUrl.orEmpty()
                    else -> earlyMeta?.thumbnailUrl.orEmpty()
                }
                val previewTitle = when (val out = inspectOutcome) {
                    is InspectOutcome.YtDlpMedia -> out.info.title
                    is InspectOutcome.DirectFile -> out.file.fileName
                    is InspectOutcome.PageMedia -> out.page.pageTitle
                    is InspectOutcome.TorrentMedia -> out.torrent.name
                    null -> earlyMeta?.title?.ifBlank { primaryUrl } ?: primaryUrl
                }
                val previewSubtitle = when (val out = inspectOutcome) {
                    is InspectOutcome.YtDlpMedia -> "${out.info.platform} • ${out.info.uploader}"
                    is InspectOutcome.DirectFile -> {
                        val sizeStr = if (out.file.contentLength > 0L) formatBytes(out.file.contentLength)
                        else str(R.string.capture_direct_unknown_size)
                        "${out.file.platform} • $sizeStr"
                    }
                    is InspectOutcome.PageMedia -> "${out.page.platform} • ${out.page.items.size}"
                    is InspectOutcome.TorrentMedia -> "Torrent • ${formatBytes(out.torrent.totalBytes)}"
                    null -> earlyMeta?.platform?.ifBlank { detectPlatform(primaryUrl) } ?: detectPlatform(primaryUrl)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 72.dp, height = 52.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .background(colors.surfaceHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewThumb.isNotBlank()) {
                            AsyncImage(
                                model = previewThumb,
                                contentDescription = previewTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = VeloIcons.Link,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewTitle,
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = previewSubtitle,
                            style = VeloDS.type.monoTabular,
                            color = colors.accent,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isInspecting) {
                    Spacer(modifier = Modifier.height(6.dp))
                    VeloLinearProgress(progress = null, height = 3.dp)
                }

                Spacer(modifier = Modifier.height(VeloSpacing.sm))
                VeloTextField(
                    value = filenameBase,
                    onValueChange = {
                        userEditedName = true
                        filenameBase = it
                    },
                    label = str(R.string.share_filename_label),
                    placeholder = "{title}",
                    leadingIcon = VeloIcons.Rename,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_share_filename_field")
                )
            }

            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                profiles.forEach { profile ->
                    val label = if (isArabicUi) profile.titleAr else profile.titleEn
                    VeloChip(
                        label = label,
                        selected = selectedProfileId == profile.id,
                        onClick = {
                            selectedProfileId = profile.id
                            onSelectProfile(profile.id)
                        },
                        modifier = Modifier.testTag("quick_share_profile_${profile.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(VeloSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = str(R.string.share_open_in_velo),
                    variant = VeloButtonVariant.Ghost,
                    onClick = onOpenInVelo,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("quick_share_open_app_btn")
                )
                VeloButton(
                    text = str(R.string.action_add_to_queue),
                    variant = VeloButtonVariant.Secondary,
                    loading = isSubmitting,
                    onClick = { submitQuickDownload(prioritize = false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_share_queue_btn")
                )
                VeloButton(
                    text = if (isBatch) str(R.string.capture_queue_all_btn, urls.size)
                    else str(R.string.action_download_now),
                    leadingIcon = VeloIcons.Capture,
                    variant = VeloButtonVariant.Primary,
                    loading = isSubmitting,
                    onClick = { submitQuickDownload(prioritize = true) },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("quick_share_download_btn")
                )
            }
        }
    }
}
