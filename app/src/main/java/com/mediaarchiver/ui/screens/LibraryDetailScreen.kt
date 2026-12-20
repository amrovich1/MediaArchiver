@file:OptIn(
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package com.mediaarchiver.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.domain.DiagnosticAction
import com.mediaarchiver.domain.ErrorCategory
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCollapsibleCard
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SharedTransitionScope.LibraryDetailScreen(
    task: DownloadTaskEntity,
    collections: List<CollectionEntity>,
    tags: List<TagEntity>,
    attachedTagIds: Set<Long>,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAssignCollection: (Long?) -> Unit,
    onToggleTag: (Long) -> Unit,
    onSaveNotes: (String) -> Unit,
    onOpenOrgManager: () -> Unit,
    onPlayVideoOrAudio: () -> Unit,
    onPlayAudioOnly: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onRedownload: () -> Unit,
    onRetryLowerQuality: () -> Unit,
    onRefreshLink: () -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onOpenPrivacySettings: () -> Unit,
    onRenameRequest: () -> Unit = {},
    onTogglePrivateVault: () -> Unit = {},
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val isFailed = task.status == TaskStatus.FAILED
    val platformName = task.platform.ifBlank { detectPlatform(task.url) }
    val timestamp = if (task.completedAt > 0L) task.completedAt else task.createdAt
    val dateLabel = remember(timestamp) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
    }
    var notesDraft by remember(task.id, task.notes) { mutableStateOf(task.notes) }

    BackHandler { onBack() }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm)
                .padding(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
        ) {
            // Top Nav Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Back,
                            contentDescription = str(R.string.onboarding_back),
                            tint = colors.textPrimary
                        )
                    }
                    Text(
                        text = str(R.string.library_detail_title),
                        style = VeloDS.type.headline,
                        color = colors.textPrimary
                    )
                }

                Row {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (task.isFavorite) VeloIcons.Favorite else VeloIcons.FavoriteBorder,
                            contentDescription = str(R.string.filter_favorites),
                            tint = if (task.isFavorite) VeloDS.sections.library.primary else colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = onTogglePrivateVault,
                        modifier = Modifier.testTag("detail_private_vault_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Privacy,
                            contentDescription = str(R.string.private_vault_toggle),
                            tint = if (task.isPrivateVault) VeloDS.sections.library.primary else colors.textSecondary
                        )
                    }
                    if (!isFailed && !task.outputUri.isNullOrBlank()) {
                        IconButton(
                            onClick = onRenameRequest,
                            modifier = Modifier.testTag("detail_rename_button")
                        ) {
                            Icon(
                                imageVector = VeloIcons.Rename,
                                contentDescription = str(R.string.rename_file_title),
                                tint = colors.textSecondary
                            )
                        }
                    }
                    if (!isFailed) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("detail_share_button")
                        ) {
                            Icon(
                                imageVector = VeloIcons.Share,
                                contentDescription = str(R.string.action_share),
                                tint = colors.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDeleteRequest,
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Delete,
                            contentDescription = str(R.string.action_remove),
                            tint = colors.danger
                        )
                    }
                }
            }

            // 16:9 Shared Element Hero Artwork
            Box(
                modifier = Modifier
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(
                            key = LibrarySharedKey(task.id, "thumb")
                        ),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(VeloRadii.xl))
                    .background(colors.surfaceHigh)
                    .clickable(
                        enabled = !isFailed,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onPlayVideoOrAudio
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (task.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (task.isAudioOnly) VeloIcons.Audio else VeloIcons.Video,
                        contentDescription = null,
                        tint = if (isFailed) colors.danger else VeloDS.sections.library.primary,
                        modifier = Modifier.size(48.dp)
                    )
                }

                if (!isFailed) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 67.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(bottom = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(VeloDS.sections.library.primary)
                                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VeloIcons.Play,
                                contentDescription = str(R.string.action_play),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                if (task.durationSec > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formatTime(task.durationSec),
                            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }

            // Title + Primary Actions Bento Card
            VeloBentoCard(tone = VeloCardTone.Elevated, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = task.title,
                    style = VeloDS.type.headline,
                    color = colors.textPrimary,
                    modifier = Modifier.sharedElement(
                        sharedContentState = rememberSharedContentState(
                            key = LibrarySharedKey(task.id, "title")
                        ),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                )

                val isNonAvDirect = task.engineKind == EngineKind.DIRECT &&
                    !task.mimeType.startsWith("video/", ignoreCase = true) &&
                    !task.mimeType.startsWith("audio/", ignoreCase = true)
                val formatLabel = when {
                    task.isAudioOnly -> task.targetFormat.uppercase()
                    task.engineKind == EngineKind.DIRECT || task.maxHeight <= 0 -> task.targetFormat.uppercase()
                    else -> "${task.maxHeight}p ${task.targetFormat.uppercase()}"
                }
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Text(
                    text = listOfNotNull(
                        platformName,
                        formatLabel,
                        if (task.fileSizeBytes > 0L) formatBytes(task.fileSizeBytes) else null
                    ).joinToString(" • "),
                    style = VeloDS.type.monoTabular,
                    color = VeloDS.sections.library.primary
                )

                if (task.checksumStatus.isNotBlank()) {
                    val isVerified = task.checksumStatus.equals("VERIFIED", ignoreCase = true)
                    val isMismatch = task.checksumStatus.equals("MISMATCH", ignoreCase = true)
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(
                                when {
                                    isVerified -> VeloDS.sections.accounts.soft(colors.isDark)
                                    isMismatch -> colors.dangerSoft
                                    else -> colors.surfaceHigh
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = when {
                                isVerified -> str(R.string.checksum_verified_badge, task.checksumAlgorithm.ifBlank { "HASH" })
                                isMismatch -> str(R.string.checksum_mismatch_badge, task.checksumAlgorithm.ifBlank { "HASH" })
                                else -> "${task.checksumAlgorithm}: ${task.checksumStatus}"
                            },
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = when {
                                isVerified -> VeloDS.states.success
                                isMismatch -> colors.danger
                                else -> colors.textSecondary
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(VeloSpacing.sm))

                if (!isFailed) {
                    VeloButton(
                        text = if (isNonAvDirect) str(R.string.action_open_file) else str(R.string.action_play),
                        leadingIcon = if (isNonAvDirect) VeloIcons.Folder else VeloIcons.Play,
                        variant = VeloButtonVariant.Primary,
                        accentColor = VeloDS.sections.library.primary,
                        fillWidth = true,
                        onClick = onPlayVideoOrAudio,
                        modifier = Modifier.testTag("detail_play_button")
                    )
                    if (!task.isAudioOnly && !isNonAvDirect) {
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        VeloButton(
                            text = str(R.string.detail_play_audio_only),
                            leadingIcon = VeloIcons.Headphones,
                            variant = VeloButtonVariant.Secondary,
                            fillWidth = true,
                            onClick = onPlayAudioOnly,
                            modifier = Modifier.testTag("detail_play_audio_only")
                        )
                    }
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                }

                VeloButton(
                    text = if (isFailed && task.downloadedBytes > 0L) str(R.string.action_retry_resume)
                    else str(R.string.action_redownload),
                    leadingIcon = VeloIcons.Refresh,
                    variant = if (isFailed) VeloButtonVariant.Primary else VeloButtonVariant.Ghost,
                    fillWidth = true,
                    onClick = onRedownload,
                    modifier = Modifier.testTag("detail_redownload_button")
                )

                if (isFailed || task.engineKind == EngineKind.DIRECT) {
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    VeloButton(
                        text = str(R.string.action_refresh_link),
                        leadingIcon = VeloIcons.Link,
                        variant = VeloButtonVariant.Secondary,
                        fillWidth = true,
                        onClick = onRefreshLink,
                        modifier = Modifier.testTag("detail_refresh_link_button")
                    )
                }

                if (isFailed && task.errorMessage.isNotBlank()) {
                    val advice = remember(task.errorMessage) {
                        ErrorDiagnostics.classify(task.errorMessage)
                    }
                    val adviceDesc = when (advice.category) {
                        ErrorCategory.AUTH_COOKIES -> str(R.string.diag_advice_auth_cookies)
                        ErrorCategory.RATE_LIMIT_BOT -> str(R.string.diag_advice_rate_limit)
                        ErrorCategory.NETWORK_TIMEOUT -> str(R.string.diag_advice_network)
                        ErrorCategory.STORAGE_FULL -> str(R.string.diag_advice_storage)
                        ErrorCategory.UNAVAILABLE_PRIVATE -> str(R.string.diag_advice_unavailable)
                        ErrorCategory.FORMAT_UNSUPPORTED -> str(R.string.diag_advice_format)
                        ErrorCategory.GENERIC -> str(R.string.diag_advice_generic)
                    }
                    val fixLabel = when (advice.action) {
                        DiagnosticAction.OPEN_PRIVACY_SETTINGS -> str(R.string.diag_fix_open_privacy)
                        DiagnosticAction.RETRY_LOWER_QUALITY -> str(R.string.diag_fix_lower_quality)
                        DiagnosticAction.RETRY_NOW -> str(R.string.action_retry)
                    }
                    Spacer(modifier = Modifier.height(VeloSpacing.sm))
                    VeloBentoCard(
                        tone = VeloCardTone.Low,
                        neonColor = colors.danger,
                        cornerRadius = VeloRadii.md,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_diagnostic_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = VeloIcons.Fix,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = str(R.string.diag_advice_title),
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                                color = colors.danger
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = adviceDesc,
                            style = VeloDS.type.caption,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = task.errorMessage,
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        VeloButton(
                            text = fixLabel,
                            leadingIcon = VeloIcons.Fix,
                            variant = VeloButtonVariant.Secondary,
                            fillWidth = true,
                            onClick = {
                                when (advice.action) {
                                    DiagnosticAction.OPEN_PRIVACY_SETTINGS -> onOpenPrivacySettings()
                                    DiagnosticAction.RETRY_LOWER_QUALITY -> onRetryLowerQuality()
                                    DiagnosticAction.RETRY_NOW -> onRedownload()
                                }
                            },
                            modifier = Modifier.testTag("detail_diagnostic_fix_button")
                        )
                    }
                    if (task.resolutionTrace.isNotBlank()) {
                        Spacer(modifier = Modifier.height(VeloSpacing.sm))
                        ResolutionTraceCard(
                            traceReport = task.resolutionTrace,
                            onCopyTrace = { onCopyText(task.resolutionTrace) }
                        )
                    }
                }
            }

            // Collapsible Media Information Card (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.detail_metadata_title),
                subtitle = dateLabel,
                leadingIcon = VeloIcons.Info,
                defaultExpanded = false,
                headerTag = "detail_metadata_card"
            ) {
                DetailInfoRow(label = str(R.string.filter_section_platform), value = platformName)
                if (task.channelName.isNotBlank()) {
                    DetailInfoRow(label = str(R.string.detail_channel), value = task.channelName)
                }
                if (task.isFromPlaylist) {
                    DetailInfoRow(label = str(R.string.detail_playlist), value = task.playlistTitle)
                }
                DetailInfoRow(
                    label = str(R.string.detail_format),
                    value = buildString {
                        append(
                            when {
                                task.isAudioOnly -> task.targetFormat.uppercase()
                                task.engineKind == EngineKind.DIRECT || task.maxHeight <= 0 -> task.targetFormat.uppercase()
                                else -> "${task.maxHeight}p ${task.targetFormat.uppercase()}"
                            }
                        )
                        if (task.fileSizeBytes > 0L) append(" • ${formatBytes(task.fileSizeBytes)}")
                    }
                )
                if (task.hasClip) {
                    DetailInfoRow(
                        label = str(R.string.detail_clip),
                        value = "${formatTime(task.clipStartSec)} → ${formatTime(task.clipEndSec)}"
                    )
                }
                DetailInfoRow(label = str(R.string.detail_date), value = dateLabel)
                if (task.displayPath.isNotBlank()) {
                    DetailInfoRow(label = str(R.string.detail_path), value = task.displayPath)
                }
            }

            // Collapsible Collections & Colored Tags Card (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.org_manage_title),
                subtitle = collections.firstOrNull { it.id == task.collectionId }?.name,
                leadingIcon = VeloIcons.Folder,
                defaultExpanded = false,
                headerTag = "detail_org_card",
                trailingHeaderContent = {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(VeloDS.sections.library.soft(colors.isDark))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                                onClick = onOpenOrgManager
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("detail_manage_org_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = str(R.string.org_manage_btn),
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                            color = VeloDS.sections.library.labelColor(colors.isDark)
                        )
                    }
                }
            ) {
                if (collections.isNotEmpty()) {
                    Text(
                        text = str(R.string.org_collections_title),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        collections.forEach { col ->
                            VeloChip(
                                label = col.name,
                                selected = task.collectionId == col.id,
                                leadingIcon = VeloIcons.Folder,
                                onClick = {
                                    onAssignCollection(if (task.collectionId == col.id) null else col.id)
                                }
                            )
                        }
                    }
                }

                if (tags.isNotEmpty()) {
                    Text(
                        text = str(R.string.org_tags_title),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        tags.forEach { tag ->
                            VeloChip(
                                label = tag.name,
                                selected = tag.id in attachedTagIds,
                                leadingIcon = VeloIcons.Label,
                                onClick = { onToggleTag(tag.id) }
                            )
                        }
                    }
                }
            }

            // Collapsible Personal Notes Card (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.detail_notes_title),
                subtitle = notesDraft.takeIf { it.isNotBlank() },
                leadingIcon = VeloIcons.Notes,
                defaultExpanded = false,
                headerTag = "detail_notes_card"
            ) {
                VeloTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    placeholder = str(R.string.detail_notes_hint),
                    leadingIcon = VeloIcons.Notes,
                    singleLine = false,
                    modifier = Modifier.testTag("detail_notes_field")
                )
                if (notesDraft.trim() != task.notes.trim()) {
                    VeloButton(
                        text = str(R.string.detail_notes_save),
                        leadingIcon = VeloIcons.Check,
                        variant = VeloButtonVariant.Secondary,
                        onClick = { onSaveNotes(notesDraft) },
                        modifier = Modifier.testTag("detail_notes_save_button")
                    )
                }
            }

            if (!isFailed && task.resolutionTrace.isNotBlank()) {
                ResolutionTraceCard(
                    traceReport = task.resolutionTrace,
                    onCopyTrace = { onCopyText(task.resolutionTrace) }
                )
            }

            // Collapsible Source Link Card (Collapsed by default)
            VeloCollapsibleCard(
                title = str(R.string.detail_source_link),
                subtitle = platformName,
                leadingIcon = VeloIcons.Link,
                defaultExpanded = false,
                headerTag = "detail_source_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    Text(
                        text = task.url,
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onCopyLink) {
                        Icon(
                            imageVector = VeloIcons.Copy,
                            contentDescription = str(R.string.action_copy_url),
                            tint = VeloDS.sections.library.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    val colors = VeloDS.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = VeloDS.type.caption,
            color = colors.textSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = VeloDS.type.monoTabular,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
