package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.data.db.SiteRuleEntity
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.data.prefs.UserAgentPreset
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@Composable
internal fun categoryDisplayLabel(category: DownloadFileCategory): String = when (category) {
    DownloadFileCategory.VIDEO -> str(R.string.cat_video)
    DownloadFileCategory.AUDIO -> str(R.string.cat_audio)
    DownloadFileCategory.IMAGE -> str(R.string.cat_image)
    DownloadFileCategory.DOCUMENT -> str(R.string.cat_document)
    DownloadFileCategory.ARCHIVE -> str(R.string.cat_archive)
    DownloadFileCategory.APK -> str(R.string.cat_apk)
    DownloadFileCategory.TORRENT -> str(R.string.cat_torrent)
    DownloadFileCategory.OTHER -> str(R.string.cat_other)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileProfilesSubPage(
    prefs: UserPreferences,
    siteRules: List<SiteRuleEntity>,
    viewModel: SettingsViewModel,
    onShowMessage: (String) -> Unit
) {
    val colors = VeloDS.colors
    var selectedCategory by remember { mutableStateOf(DownloadFileCategory.VIDEO) }
    val activeProfile = prefs.profileFor(selectedCategory)
    val isArabic = com.mediaarchiver.ui.theme.LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    var newRuleHost by remember { mutableStateOf("") }
    var newRuleSubfolder by remember { mutableStateOf("") }
    var newRuleMaxHeight by remember { mutableIntStateOf(720) }

    var subfolderDraft by remember(selectedCategory, activeProfile.subfolder) {
        mutableStateOf(activeProfile.subfolder)
    }
    var templateDraft by remember(selectedCategory, activeProfile.filenameTemplate) {
        mutableStateOf(activeProfile.filenameTemplate)
    }
    var customUaDraft by remember(prefs.customUserAgent) {
        mutableStateOf(prefs.customUserAgent)
    }
    var maxHostConn by remember(prefs.maxConnectionsPerHost) { mutableIntStateOf(prefs.maxConnectionsPerHost) }
    var connectTimeout by remember(prefs.connectTimeoutSec) { mutableIntStateOf(prefs.connectTimeoutSec) }
    var readTimeout by remember(prefs.readTimeoutSec) { mutableIntStateOf(prefs.readTimeoutSec) }
    var maxRetries by remember(prefs.maxRetries) { mutableIntStateOf(prefs.maxRetries) }
    var maxRedirects by remember(prefs.maxRedirects) { mutableIntStateOf(prefs.maxRedirects) }

    val savedToast = str(R.string.profiles_saved_toast)

    // 0) Download Preset Profiles (Fast / Highest Quality / Data Saver / Audio Only)
    val activePreset = prefs.presetProfile()
    SettingsItemCard(tone = VeloCardTone.Elevated) {
        Text(
            text = str(R.string.preset_profiles_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            prefs.downloadPresetProfiles.forEach { preset ->
                VeloChip(
                    label = if (isArabic) preset.titleAr else preset.titleEn,
                    selected = prefs.selectedProfileId == preset.id,
                    onClick = { viewModel.selectPresetProfile(preset.id) },
                    modifier = Modifier.testTag("preset_profile_${preset.id}")
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Text(
            text = "${if (activePreset.mediaType == com.mediaarchiver.data.db.MediaType.AUDIO) activePreset.audioFormat.label else "${activePreset.maxHeight}p"} • seg ${activePreset.directSegments} • frag ${activePreset.concurrentFragments}",
            style = VeloDS.type.monoTabular,
            color = colors.accent
        )
    }

    // 1) File Type Selector & Per-Type Profile Editor
    SettingsItemCard(tone = VeloCardTone.Elevated) {
        Text(
            text = str(R.string.profiles_category_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            DownloadFileCategory.entries.forEach { cat ->
                VeloChip(
                    label = categoryDisplayLabel(cat),
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    modifier = Modifier.testTag("profile_cat_${cat.name.lowercase()}")
                )
            }
        }
    }

    SettingsItemCard {
        Text(
            text = "${categoryDisplayLabel(selectedCategory)} • Downloads/Velo/${activeProfile.subfolder}",
            style = VeloDS.type.title,
            color = colors.accent
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        VeloTextField(
            value = subfolderDraft,
            onValueChange = { subfolderDraft = it },
            label = str(R.string.profiles_subfolder_label),
            placeholder = selectedCategory.defaultSubfolder,
            numeric = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        VeloTextField(
            value = templateDraft,
            onValueChange = { templateDraft = it },
            label = str(R.string.profiles_template_label),
            placeholder = "{title}",
            numeric = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(VeloSpacing.sm))

        Text(
            text = str(R.string.profiles_exists_policy_label),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(FileExistsPolicy.AUTO_RENAME, str(R.string.policy_auto_rename), "policy_rename"),
                VeloSegmentItem(FileExistsPolicy.REPLACE, str(R.string.policy_replace), "policy_replace"),
                VeloSegmentItem(FileExistsPolicy.ASK, str(R.string.policy_ask), "policy_ask")
            ),
            selected = activeProfile.existsPolicy,
            onSelect = { policy ->
                viewModel.updateFileProfile(activeProfile.copy(existsPolicy = policy))
            }
        )
        Spacer(modifier = Modifier.height(VeloSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str(R.string.profiles_segments_label),
                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${activeProfile.segments}",
                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
        }
        VeloSlider(
            value = activeProfile.segments.toFloat(),
            onValueChange = { v ->
                viewModel.updateFileProfile(activeProfile.copy(segments = v.roundToInt().coerceIn(1, 16)))
            },
            valueRange = 1f..16f,
            steps = 14
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        Text(
            text = str(R.string.speed_limit_title),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(0, 512, 1024, 2048, 5120).forEach { limit ->
                val label = if (limit == 0) str(R.string.speed_limit_unlimited)
                else str(R.string.speed_limit_kbps_fmt, limit)
                VeloChip(
                    label = label,
                    selected = activeProfile.speedLimitKbps == limit,
                    numeric = limit > 0,
                    onClick = { viewModel.updateFileProfile(activeProfile.copy(speedLimitKbps = limit)) }
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        val isApkCategory = selectedCategory == DownloadFileCategory.APK
        SettingsSwitchRow(
            title = str(R.string.profiles_open_after_label),
            subtitle = if (isApkCategory) str(R.string.profiles_open_after_apk_disabled)
            else str(R.string.profiles_open_after_sub),
            checked = if (isApkCategory) false else activeProfile.openAfterDownload,
            onCheckedChange = { enabled ->
                if (!isApkCategory) {
                    viewModel.updateFileProfile(activeProfile.copy(openAfterDownload = enabled))
                } else {
                    onShowMessage(savedToast)
                }
            },
            testTag = "switch_profile_open_after"
        )

        if (subfolderDraft.trim() != activeProfile.subfolder || templateDraft.trim() != activeProfile.filenameTemplate) {
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloButton(
                text = str(R.string.profiles_save_button),
                leadingIcon = VeloIcons.Check,
                fillWidth = true,
                onClick = {
                    viewModel.updateFileProfile(
                        activeProfile.copy(
                            subfolder = subfolderDraft.trim().ifBlank { selectedCategory.defaultSubfolder },
                            filenameTemplate = templateDraft.trim().ifBlank { "{title}" }
                        )
                    )
                    onShowMessage(savedToast)
                }
            )
        }
    }

    // 2) Global HTTP & Range Network Tuning
    SettingsItemCard {
        Text(
            text = str(R.string.profiles_network_tuning_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        SettingsKeyValueRow(label = str(R.string.profiles_max_conn_host), value = "$maxHostConn", highlightValue = true)
        VeloSlider(
            value = maxHostConn.toFloat(),
            onValueChange = { maxHostConn = it.roundToInt().coerceIn(1, 16) },
            valueRange = 1f..16f,
            steps = 14
        )

        SettingsKeyValueRow(label = str(R.string.profiles_connect_timeout), value = "${connectTimeout}s", highlightValue = true)
        VeloSlider(
            value = connectTimeout.toFloat(),
            onValueChange = { connectTimeout = it.roundToInt().coerceIn(5, 60) },
            valueRange = 5f..60f
        )

        SettingsKeyValueRow(label = str(R.string.profiles_read_timeout), value = "${readTimeout}s", highlightValue = true)
        VeloSlider(
            value = readTimeout.toFloat(),
            onValueChange = { readTimeout = it.roundToInt().coerceIn(5, 120) },
            valueRange = 5f..120f
        )

        SettingsKeyValueRow(label = str(R.string.profiles_max_retries), value = "$maxRetries", highlightValue = true)
        VeloSlider(
            value = maxRetries.toFloat(),
            onValueChange = { maxRetries = it.roundToInt().coerceIn(1, 30) },
            valueRange = 1f..30f
        )

        SettingsKeyValueRow(label = str(R.string.profiles_max_redirects), value = "$maxRedirects", highlightValue = true)
        VeloSlider(
            value = maxRedirects.toFloat(),
            onValueChange = { maxRedirects = it.roundToInt().coerceIn(1, 20) },
            valueRange = 1f..20f,
            steps = 18
        )

        VeloButton(
            text = str(R.string.profiles_save_button),
            leadingIcon = VeloIcons.Check,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = {
                viewModel.updateNetworkTuning(maxHostConn, connectTimeout, readTimeout, maxRetries, maxRedirects)
                onShowMessage(savedToast)
            },
            modifier = Modifier.testTag("save_network_tuning_button")
        )
    }

    // 3) User-Agent Preset
    SettingsItemCard {
        Text(
            text = str(R.string.profiles_ua_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(UserAgentPreset.DESKTOP, str(R.string.ua_desktop), "ua_desktop"),
                VeloSegmentItem(UserAgentPreset.MOBILE, str(R.string.ua_mobile), "ua_mobile"),
                VeloSegmentItem(UserAgentPreset.CUSTOM, str(R.string.ua_custom), "ua_custom")
            ),
            selected = prefs.userAgentPreset,
            onSelect = { preset -> viewModel.setUserAgent(preset, customUaDraft) }
        )
        if (prefs.userAgentPreset == UserAgentPreset.CUSTOM) {
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloTextField(
                value = customUaDraft,
                onValueChange = { customUaDraft = it },
                placeholder = "Mozilla/5.0 ...",
                numeric = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloButton(
                text = str(R.string.profiles_save_button),
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = {
                    viewModel.setUserAgent(UserAgentPreset.CUSTOM, customUaDraft)
                    onShowMessage(savedToast)
                }
            )
        }
    }

    // 4) Torrent Engine Settings
    SettingsItemCard {
        Text(
            text = str(R.string.profiles_torrent_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.profiles_torrent_wifi_only),
            subtitle = str(R.string.profiles_torrent_wifi_sub),
            checked = prefs.torrentWifiOnly,
            onCheckedChange = { viewModel.setTorrentSettings(it, prefs.torrentMaxActive, prefs.torrentSeedAfterFinish) },
            testTag = "switch_torrent_wifi_only"
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Text(
            text = str(R.string.profiles_torrent_max_active),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(1, "1", "torrent_active_1"),
                VeloSegmentItem(2, "2", "torrent_active_2"),
                VeloSegmentItem(3, "3", "torrent_active_3")
            ),
            selected = prefs.torrentMaxActive,
            onSelect = { maxActive ->
                viewModel.setTorrentSettings(prefs.torrentWifiOnly, maxActive, prefs.torrentSeedAfterFinish)
            }
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.profiles_torrent_seed_after),
            subtitle = str(R.string.profiles_torrent_seed_sub),
            checked = prefs.torrentSeedAfterFinish,
            onCheckedChange = { seed ->
                viewModel.setTorrentSettings(prefs.torrentWifiOnly, prefs.torrentMaxActive, seed)
            },
            testTag = "switch_torrent_seed"
        )
    }

    // 5) Per-Site Rules (Host -> Quality / Folder)
    SettingsItemCard {
        Text(
            text = str(R.string.site_rules_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Text(
            text = str(R.string.site_rules_subtitle),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloTextField(
            value = newRuleHost,
            onValueChange = { newRuleHost = it },
            label = str(R.string.site_rules_host_label),
            placeholder = if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) "pinterest.com" else "archive.org",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloTextField(
            value = newRuleSubfolder,
            onValueChange = { newRuleSubfolder = it },
            label = str(R.string.profiles_subfolder_label),
            placeholder = if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) "Pinterest" else "Archive.org",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(480, 720, 1080, 2160).forEach { h ->
                VeloChip(
                    label = "${h}p",
                    selected = newRuleMaxHeight == h,
                    numeric = true,
                    onClick = { newRuleMaxHeight = h }
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloButton(
            text = str(R.string.site_rules_add_button),
            leadingIcon = VeloIcons.Add,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = {
                val cleanHost = newRuleHost.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').removePrefix("www.")
                if (cleanHost.isNotBlank()) {
                    viewModel.upsertSiteRule(
                        SiteRuleEntity(
                            hostPattern = cleanHost,
                            preferredMaxHeight = newRuleMaxHeight,
                            customSubfolder = newRuleSubfolder.trim()
                        )
                    )
                    newRuleHost = ""
                    newRuleSubfolder = ""
                    onShowMessage(savedToast)
                }
            }
        )
        if (siteRules.isNotEmpty()) {
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            siteRules.forEach { rule ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rule.hostPattern,
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${if (rule.preferredMaxHeight > 0) "${rule.preferredMaxHeight}p" else "auto"} • ${rule.customSubfolder.ifBlank { "default" }}",
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                    }
                    VeloChip(
                        label = str(R.string.action_delete),
                        selected = false,
                        onClick = { viewModel.deleteSiteRule(rule.hostPattern) }
                    )
                }
            }
        }
    }
}
