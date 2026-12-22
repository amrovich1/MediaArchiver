package com.mediaarchiver.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.theme.LocalLocalizedContext

/** Every row mirrors a gate that exists in the code. */
@Composable
internal fun PlanComparison(ar: Boolean) {
    val rows = listOf(
        (if (ar) "تحميل بلا إعلانات أو حد يومي" else "No ads or daily limit") to true,
        (if (ar) "مكتبة منظمة" else "Organized library") to true,
        (if (ar) "خزنة سرية مشفّرة" else "Encrypted Secret Vault") to true,
        (if (ar) "أقصى اتصالات للتحميل" else "Maximum download connections") to false,
        (if (ar) "استوديو Velo للتحويل والقص" else "Velo Studio tools") to false,
        (if (ar) "استقبال وإرسال مع الكمبيوتر" else "Share with your computer") to false,
        (if (ar) "قواعد الأتمتة" else "Automation rules") to false,
        (if (ar) "المزامنة السحابية" else "Cloud sync") to false,
        (if (ar) "رمز مموّه للخزنة" else "Decoy vault PIN") to false,
        (if (ar) "الشعار الذهبي" else "Gold logo") to false
    )
    val primary = VeloDS.colors.textPrimary
    val gold = Brush.linearGradient(listOf(Color(0xFFFDE68A), Color(0xFFD97706), Color(0xFFFDE68A)))
    val shape = RoundedCornerShape(16.dp)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Cell("", primary)
            rows.forEach { Cell(it.first, primary, TextAlign.Start) }
        }
        Column(Modifier.width(64.dp).padding(vertical = 4.dp)) {
            Cell(if (ar) "مجاني" else "Free", primary, bold = true)
            rows.forEach { Mark(it.second) }
        }
        Column(
            Modifier.width(76.dp)
                .background(Color(0xFFF59E0B).copy(alpha = 0.10f), shape)
                .border(2.dp, gold, shape)
                .padding(vertical = 4.dp)
        ) {
            Cell("Premium", Color(0xFFD97706), bold = true)
            rows.forEach { Mark(true) }
        }
    }
}

@Composable
private fun Cell(text: String, color: Color, align: TextAlign = TextAlign.Center, bold: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = align,
            color = color,
            maxLines = 2,
            style = VeloDS.type.caption.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
        )
    }
}

@Composable
private fun Mark(yes: Boolean) =
    Cell(if (yes) "✓" else "✗", if (yes) Color(0xFF16A34A) else Color(0xFFDC2626), bold = true)

/** Permanent warning first, then the phone's own lock (fingerprint, pattern or PIN). */
@Composable
internal fun CancelPremiumDialog(onVerified: () -> Unit, onMessage: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val ar = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onVerified() else onClose()
    }

    @Suppress("DEPRECATION")
    fun verify() {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = keyguard.createConfirmDeviceCredentialIntent(
            if (ar) "تأكيد الإلغاء" else "Confirm cancellation",
            if (ar) "أثبت أنك صاحب الجهاز" else "Verify it is you"
        )
        if (intent == null) {
            onMessage(if (ar) "فعّل قفل الشاشة أولاً" else "Set a screen lock first")
            onClose()
        } else {
            launcher.launch(intent)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VeloDialog(
            visible = true,
            onDismiss = onClose,
            title = if (ar) "إلغاء Premium نهائياً؟" else "Cancel Premium for good?",
            confirmLabel = if (ar) "إلغاء نهائي" else "Cancel forever",
            dismissLabel = if (ar) "الاحتفاظ به" else "Keep it",
            destructive = true,
            onConfirm = { verify() }
        ) {
            Text(
                if (ar) "لا يمكن الرجوع، ولن يعمل كود التفعيل نفسه مرة أخرى." else "This can’t be undone, and the same activation code won’t work again.",
                color = VeloDS.colors.textPrimary
            )
        }
    }
}
