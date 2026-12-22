package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.mediaarchiver.ui.designsystem.VeloToggle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mediaarchiver.domain.AutomationRecipesEngine
import com.mediaarchiver.domain.AutomationRule
import com.mediaarchiver.domain.TYPE_ANY
import com.mediaarchiver.domain.TYPE_AUDIO
import com.mediaarchiver.domain.TYPE_VIDEO
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloTextField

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

    fun persist(updated: List<AutomationRule>) {
        VeloSecurePrefs.saveAutomationRules(context, updated)
        rules = updated
    }

    fun save() {
        if (!isProActive) {
            onOpenPaywall()
            return
        }
        val clean = draft.copy(
            domainContains = AutomationRecipesEngine.cleanSite(draft.domainContains),
            targetSubfolder = AutomationRecipesEngine.cleanFolder(draft.targetSubfolder)
        )
        when {
            clean.domainContains.isBlank() && clean.mediaType == TYPE_ANY ->
                onMessage(if (ar) "اكتب موقعاً أو اختر نوع الملف" else "Enter a site or pick a file type")
            clean.targetSubfolder.isBlank() && !clean.wifiOnly ->
                onMessage(if (ar) "اختر إجراءً: مجلد أو واي فاي فقط" else "Pick an action: a folder or Wi-Fi only")
            else -> {
                val named = clean.copy(
                    id = clean.id.ifBlank { System.currentTimeMillis().toString() },
                    name = clean.targetSubfolder.ifBlank { clean.domainContains.ifBlank { "Wi-Fi" } }
                )
                persist(
                    if (rules.any { it.id == named.id }) rules.map { if (it.id == named.id) named else it }
                    else rules + named
                )
                draft = emptyRule()
                onMessage(if (ar) "تم حفظ القاعدة" else "Rule saved")
            }
        }
    }

    val primary = VeloDS.colors.textPrimary
    val secondary = VeloDS.colors.textSecondary

    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (ar) "١. متى: تحميل من موقع" else "1. When: a download from", style = VeloDS.type.title, color = primary)
            VeloTextField(
                value = draft.domainContains,
                onValueChange = { draft = draft.copy(domainContains = it) },
                placeholder = if (ar) "youtube.com (فارغ = أي موقع)" else "youtube.com (blank = any site)"
            )
            Text(if (ar) "٢. بشرط: نوع الملف" else "2. Only if it is", style = VeloDS.type.title, color = primary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    TYPE_ANY to if (ar) "أي نوع" else "Any",
                    TYPE_VIDEO to if (ar) "فيديو" else "Video",
                    TYPE_AUDIO to if (ar) "صوت" else "Audio"
                ).forEach { (type, label) ->
                    VeloChip(
                        label = label,
                        selected = draft.mediaType == type,
                        onClick = { draft = draft.copy(mediaType = type) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(if (ar) "٣. نفّذ" else "3. Then", style = VeloDS.type.title, color = primary)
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
                onClick = { save() }
            )
        }
    }

    Text(
        if (rules.isEmpty()) {
            if (ar) "لا توجد قواعد. تُحفظ التحميلات كالمعتاد." else "No rules yet. Downloads are saved as usual."
        } else {
            if (ar) "تُطبّق أول قاعدة مطابقة من الأعلى." else "The first matching rule from the top applies."
        },
        style = VeloDS.type.caption,
        color = secondary
    )

    rules.forEachIndexed { index, rule ->
        VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AutomationRecipesEngine.summary(rule, ar),
                    color = if (rule.enabled) primary else secondary,
                    modifier = Modifier.weight(1f)
                )
                VeloToggle(
                    checked = rule.enabled,
                    onCheckedChange = { on -> persist(rules.map { if (it.id == rule.id) it.copy(enabled = on) else it }) }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VeloButton(
                    text = if (ar) "تعديل" else "Edit",
                    variant = VeloButtonVariant.Secondary,
                    onClick = { draft = rule }
                )
                if (index > 0) {
                    VeloButton(
                        text = if (ar) "لأعلى" else "Move up",
                        variant = VeloButtonVariant.Ghost,
                        onClick = {
                            persist(rules.toMutableList().also { it.add(index - 1, it.removeAt(index)) })
                        }
                    )
                }
                VeloButton(
                    text = if (confirmDelete == rule.id) {
                        if (ar) "تأكيد الحذف" else "Confirm"
                    } else {
                        if (ar) "حذف" else "Delete"
                    },
                    variant = VeloButtonVariant.Ghost,
                    onClick = {
                        if (confirmDelete == rule.id) {
                            persist(rules.filter { it.id != rule.id })
                            if (draft.id == rule.id) draft = emptyRule()
                        } else {
                            confirmDelete = rule.id
                        }
                    }
                )
            }
        }
    }

    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (ar) "جرّب رابطاً" else "Test a link", style = VeloDS.type.title, color = primary)
            VeloTextField(value = testLink, onValueChange = { testLink = it }, placeholder = "https://…")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VeloChip(if (ar) "فيديو" else "Video", !testAudio, { testAudio = false }, Modifier.weight(1f))
                VeloChip(if (ar) "صوت" else "Audio", testAudio, { testAudio = true }, Modifier.weight(1f))
            }
            if (testLink.isNotBlank()) {
                val match = AutomationRecipesEngine.evaluate(testLink, rules, testAudio)
                val winner = rules.firstOrNull { AutomationRecipesEngine.evaluate(testLink, listOf(it), testAudio) != null }
                Text(
                    if (match == null || winner == null) {
                        if (ar) "لا توجد قاعدة مطابقة. سيُحفظ كالمعتاد." else "No rule matches. It is saved as usual."
                    } else {
                        AutomationRecipesEngine.summary(winner, ar)
                    },
                    color = secondary
                )
            }
        }
    }
}

private fun emptyRule() = AutomationRule(id = "", name = "", domainContains = "", targetSubfolder = "")
