package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.domain.AutomationRecipesEngine
import com.mediaarchiver.domain.AutomationRule
import com.mediaarchiver.domain.TYPE_ANY
import com.mediaarchiver.domain.TYPE_AUDIO
import com.mediaarchiver.domain.TYPE_VIDEO
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle

@Composable
internal fun AutomationSection(
    ar: Boolean,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var rules by remember { mutableStateOf(VeloSecurePrefs.loadAutomationRules(context)) }
    var draft by remember { mutableStateOf(emptyRule()) }
    var confirmDelete by remember { mutableStateOf("") }
    var testLink by remember { mutableStateOf("") }
    var testAudio by remember { mutableStateOf(false) }
    val accent = VeloDS.sections.tools.primary
    val presets = remember(ar) { AutomationRecipesEngine.presetTemplates(ar) }

    fun persist(updated: List<AutomationRule>) {
        VeloSecurePrefs.saveAutomationRules(context, updated)
        rules = updated
    }

    fun addPreset(rule: AutomationRule) {
        if (!isProActive) {
            onOpenPaywall()
            return
        }
        val uid = "${System.currentTimeMillis()}_${rules.size}"
        val prepared = rule.copy(id = uid)
        persist(rules + prepared)
        onMessage(if (ar) "تمت إضافة القاعدة السريعة ✓" else "Quick rule added")
    }

    fun save() {
        if (!isProActive) {
            onOpenPaywall()
            return
        }
        val clean = draft.copy(
            domainContains = AutomationRecipesEngine.cleanSite(draft.domainContains),
            targetSubfolder = AutomationRecipesEngine.cleanFolder(draft.targetSubfolder),
            keywordContains = draft.keywordContains.trim()
        )
        when {
            clean.domainContains.isBlank() && clean.mediaType == TYPE_ANY && clean.keywordContains.isBlank() ->
                onMessage(if (ar) "اكتب موقعاً أو كلمة مفتاحية أو اختر نوع الملف" else "Enter a site, keyword, or pick a file type")
            clean.targetSubfolder.isBlank() && !clean.wifiOnly ->
                onMessage(if (ar) "اختر إجراءً: مجلد أو واي فاي فقط" else "Pick an action: a folder or Wi-Fi only")
            else -> {
                val named = clean.copy(
                    id = clean.id.ifBlank { "${System.currentTimeMillis()}_${rules.size}" },
                    name = clean.targetSubfolder.ifBlank {
                        clean.domainContains.ifBlank {
                            clean.keywordContains.ifBlank { "Wi-Fi" }
                        }
                    }
                )
                persist(
                    if (rules.any { it.id == named.id }) rules.map { if (it.id == named.id) named else it }
                    else rules + named
                )
                draft = emptyRule()
                onMessage(if (ar) "تم حفظ القاعدة ✓" else "Rule saved")
            }
        }
    }

    val primary = VeloDS.colors.textPrimary
    val secondary = VeloDS.colors.textSecondary

    // Quick Starter Presets (2-column grid, zero horizontal scrolling)
    VeloBentoCard(tone = VeloCardTone.Low, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = VeloIcons.Smart,
                    color = accent,
                    size = 38.dp,
                    iconSize = 20.dp,
                    idlePhaseSeed = "auto_presets"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ar) "قوالب قواعد سريعة (بلمسة واحدة)" else "One-Tap Starter Rules",
                        style = VeloDS.type.title.copy(lineHeight = 1.4.em),
                        color = primary
                    )
                    Text(
                        text = if (ar) "أضف عدة قواعد منظمة فوراً وعدّلها بحرية" else "Add multiple ready-made rules and customize freely",
                        style = VeloDS.type.caption,
                        color = secondary
                    )
                }
            }
            presets.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPresets.forEach { preset ->
                        VeloButton(
                            text = preset.title,
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Secondary,
                            accentColor = accent,
                            compact = true,
                            onClick = { addPreset(preset.rule) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowPresets.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }

    // Rule Builder Card
    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = VeloIcons.Bolt,
                    color = accent,
                    size = 38.dp,
                    iconSize = 20.dp,
                    idlePhaseSeed = "auto_builder"
                )
                Text(
                    text = if (draft.id.isBlank()) {
                        if (ar) "إنشاء قاعدة أتمتة جديدة" else "Create Automation Rule"
                    } else {
                        if (ar) "تعديل القاعدة المحددة" else "Edit Selected Rule"
                    },
                    style = VeloDS.type.title.copy(lineHeight = 1.45.em),
                    color = primary,
                    modifier = Modifier.weight(1f)
                )
                if (draft.id.isNotBlank()) {
                    StudioIconButton(
                        icon = VeloIcons.Close,
                        contentDescription = if (ar) "إلغاء التعديل" else "Cancel edit",
                        onClick = { draft = emptyRule() }
                    )
                }
            }
            Text(if (ar) "١. متى: تحميل من موقع" else "1. When: a download from", style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold), color = primary)
            VeloTextField(
                value = draft.domainContains,
                onValueChange = { draft = draft.copy(domainContains = it) },
                placeholder = if (ar) "youtube.com أو فارغ لأي موقع" else "youtube.com (blank = any site)"
            )
            VeloTextField(
                value = draft.keywordContains,
                onValueChange = { draft = draft.copy(keywordContains = it) },
                placeholder = if (ar) "كلمات في الرابط مثل: reel, course (اختياري)" else "Link keywords e.g. reel, lecture (optional)"
            )
            Text(if (ar) "٢. بشرط: نوع الملف" else "2. Only if it is", style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold), color = primary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    TYPE_ANY to if (ar) "أي نوع" else "Any",
                    TYPE_VIDEO to if (ar) "فيديو" else "Video",
                    TYPE_AUDIO to if (ar) "صوت" else "Audio"
                ).forEach { (type, label) ->
                    VeloChip(
                        label = label,
                        selected = draft.mediaType == type,
                        accentColor = accent,
                        onClick = { draft = draft.copy(mediaType = type) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(if (ar) "٣. نفّذ" else "3. Then", style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold), color = primary)
            VeloTextField(
                value = draft.targetSubfolder,
                onValueChange = { draft = draft.copy(targetSubfolder = it) },
                placeholder = if (ar) "اسم المجلد داخل Velo (اختياري)" else "Folder inside Velo (optional)"
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ar) "على الواي فاي فقط" else "Wi-Fi only", color = primary, modifier = Modifier.weight(1f))
                VeloToggle(checked = draft.wifiOnly, onCheckedChange = { draft = draft.copy(wifiOnly = it) })
            }
            VeloButton(
                text = if (draft.id.isBlank()) {
                    if (ar) "إضافة القاعدة" else "Add rule"
                } else {
                    if (ar) "حفظ التعديل" else "Save changes"
                },
                leadingIcon = if (draft.id.isBlank()) VeloIcons.Add else VeloIcons.Check,
                accentColor = accent,
                fillWidth = true,
                onClick = { save() }
            )
        }
    }

    // Active Rules Header + Batch Controls
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val activeCount = rules.count { it.enabled }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (ar) "القواعد المحفوظة (${rules.size})" else "Saved Rules (${rules.size})",
                    style = VeloDS.type.title.copy(lineHeight = 1.4.em),
                    color = primary
                )
                if (rules.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (ar) "$activeCount مفعّلة" else "$activeCount active",
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                    }
                }
            }
            Text(
                text = if (rules.isEmpty()) {
                    if (ar) "لا توجد قواعد. تُحفظ التحميلات كالمعتاد." else "No rules yet. Downloads are saved as usual."
                } else {
                    if (ar) "تُطبّق أول قاعدة مطابقة من الأعلى للأسفل." else "First matching enabled rule from top applies."
                },
                style = VeloDS.type.caption,
                color = secondary
            )
        }
        if (rules.size >= 2) {
            val allOn = rules.all { it.enabled }
            VeloButton(
                text = if (allOn) {
                    if (ar) "إيقاف الكل" else "Pause all"
                } else {
                    if (ar) "تفعيل الكل" else "Enable all"
                },
                variant = VeloButtonVariant.Secondary,
                compact = true,
                accentColor = accent,
                onClick = { persist(rules.map { it.copy(enabled = !allOn) }) }
            )
        }
    }

    rules.forEachIndexed { index, rule ->
        VeloBentoCard(
            tone = if (rule.enabled) VeloCardTone.Default else VeloCardTone.Low,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .background(if (rule.enabled) accent.copy(alpha = 0.14f) else VeloDS.colors.surfaceHigh)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                        color = if (rule.enabled) accent else secondary
                    )
                }
                Text(
                    AutomationRecipesEngine.summary(rule, ar),
                    color = if (rule.enabled) primary else secondary,
                    style = VeloDS.type.body,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )
                VeloToggle(
                    checked = rule.enabled,
                    onCheckedChange = { on -> persist(rules.map { if (it.id == rule.id) it.copy(enabled = on) else it }) }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconButton(
                    icon = VeloIcons.MoveTop,
                    contentDescription = if (ar) "نقل لأعلى" else "Move up",
                    enabled = index > 0,
                    onClick = {
                        if (index > 0) persist(rules.toMutableList().also { it.add(index - 1, it.removeAt(index)) })
                    }
                )
                StudioIconButton(
                    icon = VeloIcons.MoveDown,
                    contentDescription = if (ar) "نقل لأسفل" else "Move down",
                    enabled = index < rules.lastIndex,
                    onClick = {
                        if (index < rules.lastIndex) persist(rules.toMutableList().also { it.add(index + 1, it.removeAt(index)) })
                    }
                )
                StudioIconButton(
                    icon = VeloIcons.Copy,
                    contentDescription = if (ar) "تكرار القاعدة" else "Duplicate rule",
                    accentColor = accent,
                    onClick = {
                        if (!isProActive) {
                            onOpenPaywall()
                        } else {
                            val clone = rule.copy(
                                id = "${System.currentTimeMillis()}_${rules.size}",
                                name = "${rule.name}_copy"
                            )
                            persist(rules.toMutableList().also { it.add(index + 1, clone) })
                        }
                    }
                )
                StudioIconButton(
                    icon = VeloIcons.Rename,
                    contentDescription = if (ar) "تعديل" else "Edit",
                    accentColor = accent,
                    onClick = { draft = rule }
                )
                if (confirmDelete == rule.id) {
                    VeloButton(
                        text = if (ar) "تأكيد" else "Confirm",
                        variant = VeloButtonVariant.Destructive,
                        compact = true,
                        onClick = {
                            persist(rules.filter { it.id != rule.id })
                            if (draft.id == rule.id) draft = emptyRule()
                            confirmDelete = ""
                        }
                    )
                } else {
                    StudioIconButton(
                        icon = VeloIcons.Delete,
                        contentDescription = if (ar) "حذف" else "Delete",
                        accentColor = VeloDS.colors.danger,
                        onClick = { confirmDelete = rule.id }
                    )
                }
            }
        }
    }

    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = VeloIcons.Search,
                    color = accent,
                    size = 36.dp,
                    iconSize = 18.dp,
                    idlePhaseSeed = "auto_test"
                )
                Text(if (ar) "جرّب رابطاً" else "Test a link", style = VeloDS.type.title.copy(lineHeight = 1.4.em), color = primary)
            }
            VeloTextField(value = testLink, onValueChange = { testLink = it }, placeholder = "https://…")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VeloChip(if (ar) "فيديو" else "Video", !testAudio, { testAudio = false }, Modifier.weight(1f), accentColor = accent)
                VeloChip(if (ar) "صوت" else "Audio", testAudio, { testAudio = true }, Modifier.weight(1f), accentColor = accent)
            }
            if (testLink.isNotBlank()) {
                val match = AutomationRecipesEngine.evaluate(testLink, rules, testAudio)
                val winner = rules.firstOrNull { it.enabled && AutomationRecipesEngine.evaluate(testLink, listOf(it), testAudio) != null }
                Text(
                    if (match == null || winner == null) {
                        if (ar) "لا توجد قاعدة مطابقة. سيُحفظ كالمعتاد." else "No rule matches. It is saved as usual."
                    } else {
                        AutomationRecipesEngine.summary(winner, ar)
                    },
                    color = if (winner != null) accent else secondary
                )
            }
        }
    }
}

private fun emptyRule() = AutomationRule(id = "", name = "", domainContains = "", targetSubfolder = "")
