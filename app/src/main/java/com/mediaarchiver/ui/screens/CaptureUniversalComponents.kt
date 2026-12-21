package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCollapsibleCard
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureUiState
import com.mediaarchiver.ui.viewmodel.InspectUi

@Composable
internal fun CategoryOverrideStrip(
    detectedCategory: DownloadFileCategory,
    manualOverride: DownloadFileCategory?,
    onSelectOverride: (DownloadFileCategory?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    var expanded by remember { mutableStateOf(false) }
    val activeCategory = manualOverride ?: detectedCategory
    val activeLabel = categoryDisplayLabel(activeCategory)
    val autoSuffix = if (manualOverride == null) " (${str(R.string.category_auto_tag)})" else ""

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = str(R.string.capture_file_category_label),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Box {
            VeloChip(
                label = "$activeLabel$autoSuffix • Downloads/Velo/${activeCategory.defaultSubfolder}",
                selected = manualOverride != null,
                leadingIcon = VeloIcons.Folder,
                onClick = { expanded = true },
                modifier = Modifier.testTag("capture_category_override_chip")
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("${str(R.string.category_auto_detect)} (${categoryDisplayLabel(detectedCategory)})") },
                    onClick = {
                        onSelectOverride(null)
                        expanded = false
                    }
                )
                HorizontalDivider()
                DownloadFileCategory.entries.forEach { cat ->
                    DropdownMenuItem(
                        text = {
                            Text("${categoryDisplayLabel(cat)} • Downloads/Velo/${cat.defaultSubfolder}")
                        },
                        onClick = {
                            onSelectOverride(cat)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TorrentInspectCard(
    state: InspectUi.TorrentReady,
    onToggleFile: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onToggleSequential: (Boolean) -> Unit
) {
    val colors = VeloDS.colors
    val selectedBytes = remember(state.torrent.files, state.selectedIndices) {
        state.torrent.files.filter { it.index in state.selectedIndices }.sumOf { it.sizeBytes }
    }

    VeloBentoCard(
        tone = VeloCardTone.Default,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("torrent_inspect_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.torrent.name,
                    style = VeloDS.type.title,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${state.selectedIndices.size}/${state.torrent.files.size} • ${formatBytes(selectedBytes)} / ${formatBytes(state.torrent.totalBytes)}",
                    style = VeloDS.type.monoTabular,
                    color = colors.accent
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = str(R.string.playlist_select_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(true) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    text = str(R.string.playlist_clear_all),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onSelectAll(false) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (state.torrent.infoHash.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Hash: ${state.torrent.infoHash.take(16)}…",
                style = VeloDS.type.monoTabular,
                color = colors.textMuted
            )
        }

        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str(R.string.torrent_sequential_title),
                    style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                Text(
                    text = str(R.string.torrent_sequential_sub),
                    style = VeloDS.type.caption,
                    color = colors.textSecondary
                )
            }
            VeloToggle(
                checked = state.sequential,
                onCheckedChange = onToggleSequential,
                contentDesc = str(R.string.torrent_sequential_title),
                modifier = Modifier.testTag("torrent_sequential_toggle")
            )
        }

        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(state.torrent.files, key = { it.index }) { file ->
                val checked = file.index in state.selectedIndices
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .background(if (checked) colors.accentSoft.copy(alpha = 0.35f) else colors.surfaceLow)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onToggleFile(file.index) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggleFile(file.index) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.accent,
                            checkmarkColor = colors.onAccent
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.path,
                            style = VeloDS.type.body,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatBytes(file.sizeBytes),
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResolutionTraceCard(
    traceReport: String,
    onCopyTrace: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (traceReport.isBlank()) return
    val colors = VeloDS.colors
    VeloCollapsibleCard(
        title = str(R.string.trace_card_title),
        subtitle = "${traceReport.lines().count { it.isNotBlank() }} ${str(R.string.trace_steps_unit)}",
        leadingIcon = VeloIcons.Info,
        defaultExpanded = false,
        headerTag = "resolution_trace_card",
        trailingHeaderContent = {
            IconButton(
                onClick = onCopyTrace,
                modifier = Modifier.testTag("copy_trace_button")
            ) {
                Icon(
                    imageVector = VeloIcons.Copy,
                    contentDescription = str(R.string.action_copy_trace),
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = traceReport,
            style = VeloDS.type.monoTabular,
            color = colors.textSecondary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UniversalAdvancedOptionsCard(
    state: CaptureUiState,
    onUpdateAdvanced: (
        referer: String,
        customHeaders: String,
        basicUser: String,
        basicPass: String,
        mirrors: String,
        checksum: String,
        accountDomain: String
    ) -> Unit,
    onNavigateToAccounts: () -> Unit
) {
    val colors = VeloDS.colors
    val configuredCount = listOf(
        state.refererInput.isNotBlank(),
        state.customHeadersInput.isNotBlank(),
        state.basicAuthUser.isNotBlank(),
        state.mirrorsInput.isNotBlank(),
        state.expectedChecksumInput.isNotBlank(),
        state.selectedAccountDomain.isNotBlank()
    ).count { it }

    VeloCollapsibleCard(
        title = str(R.string.universal_advanced_title),
        subtitle = if (configuredCount > 0) str(R.string.universal_advanced_active_fmt, configuredCount) else "",
        leadingIcon = VeloIcons.Privacy,
        defaultExpanded = false,
        headerTag = "universal_advanced_card",
        modifier = Modifier.fillMaxWidth()
    ) {
        VeloTextField(
            value = state.refererInput,
            onValueChange = {
                onUpdateAdvanced(
                    it,
                    state.customHeadersInput,
                    state.basicAuthUser,
                    state.basicAuthPass,
                    state.mirrorsInput,
                    state.expectedChecksumInput,
                    state.selectedAccountDomain
                )
            },
            label = str(R.string.adv_referer_label),
            placeholder = "https://example.com/",
            leadingIcon = VeloIcons.Link,
            modifier = Modifier.testTag("adv_referer_input")
        )

        VeloTextField(
            value = state.customHeadersInput,
            onValueChange = {
                onUpdateAdvanced(
                    state.refererInput,
                    it,
                    state.basicAuthUser,
                    state.basicAuthPass,
                    state.mirrorsInput,
                    state.expectedChecksumInput,
                    state.selectedAccountDomain
                )
            },
            label = str(R.string.adv_headers_label),
            placeholder = "Origin: https://example.com\nX-Custom: value",
            singleLine = false,
            maxLines = 4,
            numeric = true,
            modifier = Modifier.testTag("adv_headers_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            VeloTextField(
                value = state.basicAuthUser,
                onValueChange = {
                    onUpdateAdvanced(
                        state.refererInput,
                        state.customHeadersInput,
                        it,
                        state.basicAuthPass,
                        state.mirrorsInput,
                        state.expectedChecksumInput,
                        state.selectedAccountDomain
                    )
                },
                label = str(R.string.adv_basic_user),
                placeholder = "user",
                modifier = Modifier.weight(1f)
            )
            VeloTextField(
                value = state.basicAuthPass,
                onValueChange = {
                    onUpdateAdvanced(
                        state.refererInput,
                        state.customHeadersInput,
                        state.basicAuthUser,
                        it,
                        state.mirrorsInput,
                        state.expectedChecksumInput,
                        state.selectedAccountDomain
                    )
                },
                label = str(R.string.adv_basic_pass),
                placeholder = "••••••",
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }

        VeloTextField(
            value = state.mirrorsInput,
            onValueChange = {
                onUpdateAdvanced(
                    state.refererInput,
                    state.customHeadersInput,
                    state.basicAuthUser,
                    state.basicAuthPass,
                    it,
                    state.expectedChecksumInput,
                    state.selectedAccountDomain
                )
            },
            label = str(R.string.adv_mirrors_label),
            placeholder = "https://mirror1.example.com/file\nhttps://mirror2.example.com/file",
            singleLine = false,
            maxLines = 4,
            numeric = true,
            modifier = Modifier.testTag("adv_mirrors_input")
        )

        VeloTextField(
            value = state.expectedChecksumInput,
            onValueChange = {
                onUpdateAdvanced(
                    state.refererInput,
                    state.customHeadersInput,
                    state.basicAuthUser,
                    state.basicAuthPass,
                    state.mirrorsInput,
                    it,
                    state.selectedAccountDomain
                )
            },
            label = str(R.string.adv_checksum_label),
            placeholder = "MD5 / SHA-1 / SHA-256",
            numeric = true,
            modifier = Modifier.testTag("adv_checksum_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str(R.string.adv_account_session_label),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                Text(
                    text = str(R.string.adv_manage_accounts),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClick = onNavigateToAccounts
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("adv_manage_accounts_button")
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloChip(
                    label = str(R.string.category_auto_tag),
                    selected = state.selectedAccountDomain.isBlank(),
                    onClick = {
                        onUpdateAdvanced(
                            state.refererInput,
                            state.customHeadersInput,
                            state.basicAuthUser,
                            state.basicAuthPass,
                            state.mirrorsInput,
                            state.expectedChecksumInput,
                            ""
                        )
                    }
                )
                state.signedInDomains.forEach { domain ->
                    VeloChip(
                        label = domain,
                        selected = state.selectedAccountDomain == domain,
                        onClick = {
                            onUpdateAdvanced(
                                state.refererInput,
                                state.customHeadersInput,
                                state.basicAuthUser,
                                state.basicAuthPass,
                                state.mirrorsInput,
                                state.expectedChecksumInput,
                                domain
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun UniversalCaptureDialogs(
    state: CaptureUiState,
    onConfirmHttp: () -> Unit,
    onDismissHttp: () -> Unit,
    onConfirmApk: () -> Unit,
    onDismissApk: () -> Unit,
    onConfirmDuplicate: () -> Unit,
    onDismissDuplicate: () -> Unit,
    onDismissAuthPrompt: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onOpenSniffer: (String) -> Unit,
    onDismissSnifferPrompt: () -> Unit,
    onForceDirect: () -> Unit
) {
    val colors = VeloDS.colors

    VeloDialog(
        visible = state.pendingHttpWarningPrioritize != null,
        onDismiss = onDismissHttp,
        title = str(R.string.security_http_title),
        confirmLabel = str(R.string.security_http_proceed),
        onConfirm = onConfirmHttp,
        dismissLabel = str(R.string.action_cancel),
        destructive = true
    ) {
        Text(
            text = str(R.string.security_http_body),
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }

    VeloDialog(
        visible = state.pendingApkWarningPrioritize != null,
        onDismiss = onDismissApk,
        title = str(R.string.security_apk_title),
        confirmLabel = str(R.string.security_apk_proceed),
        onConfirm = onConfirmApk,
        dismissLabel = str(R.string.action_cancel),
        destructive = true
    ) {
        Text(
            text = str(R.string.security_apk_body),
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }

    val dup = state.pendingDuplicateTask
    VeloDialog(
        visible = dup != null,
        onDismiss = onDismissDuplicate,
        title = str(R.string.duplicate_title),
        confirmLabel = str(R.string.duplicate_download_again),
        onConfirm = onConfirmDuplicate,
        dismissLabel = str(R.string.action_cancel)
    ) {
        if (dup != null) {
            Text(
                text = str(R.string.duplicate_body, dup.title, dup.status.name),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
        }
    }

    val authPrompt = state.pendingAuthPrompt
    VeloDialog(
        visible = authPrompt != null,
        onDismiss = onDismissAuthPrompt,
        title = str(R.string.auth_prompt_title),
        confirmLabel = str(R.string.adv_manage_accounts),
        onConfirm = {
            onDismissAuthPrompt()
            onNavigateToAccounts()
        },
        dismissLabel = str(R.string.action_cancel)
    ) {
        if (authPrompt != null) {
            Text(
                text = authPrompt.message ?: str(R.string.auth_prompt_default),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            VeloButton(
                text = str(R.string.action_webview_sniffer),
                leadingIcon = VeloIcons.Public,
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = {
                    val url = authPrompt.rawUrl
                    onDismissAuthPrompt()
                    onOpenSniffer(url)
                }
            )
        }
    }

    val snifferPrompt = state.pendingSnifferPrompt
    VeloDialog(
        visible = snifferPrompt != null,
        onDismiss = onDismissSnifferPrompt,
        title = str(R.string.sniffer_prompt_title),
        confirmLabel = str(R.string.action_webview_sniffer),
        onConfirm = {
            val url = snifferPrompt?.rawUrl ?: state.urlInput
            onDismissSnifferPrompt()
            onOpenSniffer(url)
        },
        dismissLabel = str(R.string.action_cancel)
    ) {
        if (snifferPrompt != null) {
            Text(
                text = snifferPrompt.message ?: str(R.string.sniffer_prompt_default),
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            VeloButton(
                text = str(R.string.action_force_direct),
                leadingIcon = VeloIcons.Bolt,
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = {
                    onDismissSnifferPrompt()
                    onForceDirect()
                }
            )
        }
    }
}
