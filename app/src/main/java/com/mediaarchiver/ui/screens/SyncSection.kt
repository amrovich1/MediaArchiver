package com.mediaarchiver.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mediaarchiver.domain.WebDavSyncWorker
import com.mediaarchiver.engine.WebDavClient
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private fun explain(error: String, ar: Boolean): String = when {
    "401" in error || "403" in error ->
        if (ar) "اسم المستخدم أو كلمة المرور غلط" else "Wrong username or password"
    "404" in error || "409" in error ->
        if (ar) "المجلد مش موجود على السيرفر" else "That folder does not exist on the server"
    else -> if (ar) "تعذّر الوصول للسيرفر. راجع العنوان والإنترنت" else "Can’t reach the server. Check the address and internet"
}

@Composable
internal fun SyncSection(
    ar: Boolean,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberVeloHaptics()
    val reduceMotion = VeloDS.reduceMotion
    val syncAccent = VeloDS.sections.browser.primary
    var config by remember { mutableStateOf(VeloSecurePrefs.loadWebDavConfig(context)) }
    var editing by remember { mutableStateOf(config.serverBaseUrl.isBlank()) }
    var testing by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val live by WebDavSyncWorker.live.collectAsState()
    val primary = VeloDS.colors.textPrimary
    val secondary = VeloDS.colors.textSecondary

    fun persist(updated: com.mediaarchiver.domain.WebDavSyncConfig) {
        config = updated
        VeloSecurePrefs.saveWebDavConfig(context, updated)
    }

    fun syncNow() {
        if (!isProActive) onOpenPaywall()
        else {
            haptics.confirm()
            WebDavSyncWorker.triggerImmediateSync(context, config.wifiOnly)
        }
    }

    fun testAndSave() {
        if (!isProActive) {
            onOpenPaywall()
            return
        }
        val url = config.serverBaseUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            haptics.warning()
            onMessage(if (ar) "العنوان لازم يبدأ بـ https://" else "The address must start with https://")
            return
        }
        testing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                WebDavClient.listDirectory(url, config.username, config.password)
            }
            testing = false
            result.onSuccess {
                haptics.success()
                persist(config.copy(serverBaseUrl = url, enabled = true))
                editing = false
                onMessage(if (ar) "الاتصال ناجح" else "Connected")
            }.onFailure {
                haptics.warning()
                onMessage(explain(it.message.orEmpty(), ar))
            }
        }
    }

    VeloBentoCard(
        tone = if (config.enabled && !editing) VeloCardTone.Elevated else VeloCardTone.Default,
        neonBorder = config.enabled && !editing,
        neonColor = syncAccent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VeloSectionIconBadge(
                    icon = VeloIcons.CloudSync,
                    color = syncAccent,
                    size = 38.dp,
                    iconSize = 20.dp,
                    idlePhaseSeed = "webdav_sync_hdr"
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (editing) {
                            if (ar) "ربط خادم WebDAV" else "Connect WebDAV server"
                        } else {
                            if (ar) "مزامنة WebDAV" else "WebDAV Sync"
                        },
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                        color = primary
                    )
                    Text(
                        text = statusText(context, live, ar),
                        style = VeloDS.type.caption,
                        color = secondary,
                        maxLines = 2
                    )
                }
            }

            if (editing) {
                VeloTextField(
                    value = config.serverBaseUrl,
                    onValueChange = { config = config.copy(serverBaseUrl = it) },
                    placeholder = if (ar) "رابط مجلد WebDAV" else "WebDAV folder link"
                )
                VeloTextField(
                    value = config.username,
                    onValueChange = { config = config.copy(username = it) },
                    placeholder = if (ar) "اسم المستخدم" else "Username"
                )
                VeloTextField(
                    value = config.password,
                    onValueChange = { config = config.copy(password = it) },
                    placeholder = if (ar) "كلمة المرور" else "Password",
                    visualTransformation = PasswordVisualTransformation()
                )
                if (config.serverBaseUrl.startsWith("http://")) {
                    Text(
                        if (ar) "تنبيه: http بيبعت كلمة المرور من غير تشفير" else "Warning: http sends your password unencrypted",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = VeloDS.colors.danger
                    )
                }
                VeloButton(
                    text = if (testing) {
                        if (ar) "جارٍ الاختبار…" else "Testing…"
                    } else {
                        if (ar) "اختبار وحفظ" else "Test and save"
                    },
                    leadingIcon = VeloIcons.Check,
                    accentColor = syncAccent,
                    fillWidth = true,
                    enabled = !testing,
                    onClick = { testAndSave() }
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ar) "رفع تلقائي بعد التحميل" else "Upload after each download", color = primary, modifier = Modifier.weight(1f))
                    VeloToggle(checked = config.enabled, onCheckedChange = { persist(config.copy(enabled = it)) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ar) "على الواي فاي فقط" else "Wi-Fi only", color = primary, modifier = Modifier.weight(1f))
                    VeloToggle(checked = config.wifiOnly, onCheckedChange = { persist(config.copy(wifiOnly = it)) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VeloButton(
                        text = if (ar) "مزامنة الآن" else "Sync now",
                        leadingIcon = VeloIcons.CloudSync,
                        accentColor = syncAccent,
                        enabled = config.enabled && live?.phase != WebDavSyncWorker.RUNNING,
                        onClick = { syncNow() },
                        modifier = Modifier.weight(1f)
                    )
                    VeloButton(
                        text = if (ar) "تعديل السيرفر" else "Edit server",
                        leadingIcon = VeloIcons.Settings,
                        variant = VeloButtonVariant.Secondary,
                        accentColor = syncAccent,
                        onClick = {
                            haptics.tick()
                            editing = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    VeloButton(
        text = if (ar) "إيه اللي بيتزامن؟" else "What gets synced?",
        leadingIcon = VeloIcons.Info,
        variant = VeloButtonVariant.Secondary,
        accentColor = syncAccent,
        fillWidth = true,
        compact = true,
        onClick = {
            haptics.tick()
            info = !info
        }
    )
    AnimatedVisibility(
        visible = info,
        enter = VeloMotion.accordionEnter(reduceMotion),
        exit = VeloMotion.accordionExit(reduceMotion)
    ) {
        VeloBentoCard(tone = VeloCardTone.Low, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (ar) {
                    "تحميلاتك المكتملة بتترفع للمجلد ده بس. مفيش تنزيل ولا مسح من السيرفر، والملف اللي اترفع مش بيترفع تاني. " +
                        "لو فيه ملف بنفس الاسم بالظبط على السيرفر بيتكتب فوقه. الخزنة السرية مش بتترفع أبدًا."
                } else {
                    "Finished downloads are uploaded to that folder only. Nothing is downloaded or deleted, and a sent file isn’t sent again. " +
                        "A server file with exactly the same name is overwritten. The Secret Vault is never uploaded."
                },
                style = VeloDS.type.caption,
                color = secondary
            )
        }
    }
}

private fun statusText(context: Context, live: WebDavSyncWorker.Status?, ar: Boolean): String {
    if (live?.phase == WebDavSyncWorker.QUEUED) {
        return if (ar) "في انتظار الشبكة المناسبة…" else "Waiting for a suitable network…"
    }
    if (live?.phase == WebDavSyncWorker.RUNNING) {
        return if (ar) "جارٍ رفع ${live.done + 1} من ${live.total}" else "Uploading ${live.done + 1} of ${live.total}"
    }
    val prefs = context.getSharedPreferences(WebDavSyncWorker.PREFS, Context.MODE_PRIVATE)
    val at = prefs.getLong("last_at", 0L)
    if (at == 0L) return if (ar) "لسه مترفعش حاجة" else "Nothing uploaded yet"
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at))
    val ok = prefs.getInt("last_ok", 0)
    val failed = prefs.getInt("last_failed", 0)
    val summary = if (ar) "آخر رفع $time: نجح $ok، فشل $failed" else "Last upload $time: $ok sent, $failed failed"
    return if (failed > 0) summary + "\n" + explain(prefs.getString("last_error", "").orEmpty(), ar) else summary
}
