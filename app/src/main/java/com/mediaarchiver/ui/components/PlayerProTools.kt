package com.mediaarchiver.ui.components

import android.media.audiofx.Equalizer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloCircularProgress
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Locale

enum class EqualizerPreset(val labelEn: String, val labelAr: String, val gainsPct: List<Float>) {
    FLAT("Flat", "متوازن", listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f)),
    BASS("Bass Boost", "تعزيز الجهير", listOf(0.85f, 0.72f, 0.5f, 0.48f, 0.52f)),
    VOCAL("Vocal", "وضوح الصوت", listOf(0.38f, 0.52f, 0.80f, 0.78f, 0.55f)),
    CINEMA("Cinema", "سينما", listOf(0.75f, 0.58f, 0.54f, 0.68f, 0.78f))
}

/**
 * 5-band real Android AudioFX Equalizer wrapper bound to ExoPlayer's audioSessionId.
 */
class VeloEqualizerController(audioSessionId: Int) {
    private var eq: Equalizer? = runCatching {
        if (audioSessionId > 0) Equalizer(0, audioSessionId).apply { enabled = true } else null
    }.getOrNull()

    val isSupported: Boolean get() = eq != null
    val numBands: Int get() = eq?.numberOfBands?.toInt()?.coerceAtMost(5) ?: 5
    private val minLevel: Int get() = eq?.bandLevelRange?.getOrNull(0)?.toInt() ?: -1500
    private val maxLevel: Int get() = eq?.bandLevelRange?.getOrNull(1)?.toInt() ?: 1500

    fun bandCenterLabel(index: Int): String {
        val hz = eq?.let { runCatching { it.getCenterFreq(index.toShort()) / 1000 }.getOrNull() }
            ?: listOf(60, 230, 910, 3600, 14000).getOrElse(index) { 1000 }
        return if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
    }

    fun applyBandFraction(bandIdx: Int, fraction: Float) {
        val fx = eq ?: return
        if (bandIdx >= fx.numberOfBands) return
        val level = (minLevel + (maxLevel - minLevel) * fraction.coerceIn(0f, 1f)).toInt().toShort()
        runCatching { fx.setBandLevel(bandIdx.toShort(), level) }
    }

    fun applyPreset(preset: EqualizerPreset) {
        preset.gainsPct.forEachIndexed { idx, frac -> applyBandFraction(idx, frac) }
    }

    fun release() {
        runCatching { eq?.release() }
        eq = null
    }
}

data class DlnaRendererDevice(
    val friendlyName: String,
    val locationUrl: String,
    val controlUrl: String
)

/**
 * Zero-dependency SSDP + UPnP AVTransport LAN caster for Smart TVs and DLNA renderers.
 */
object DlnaCastManager {
    suspend fun discoverRenderers(timeoutMs: Int = 2200): List<DlnaRendererDevice> = withContext(Dispatchers.IO) {
        val foundLocations = LinkedHashSet<String>()
        val probe = buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: 239.255.255.250:1900\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: 2\r\n")
            append("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)

        runCatching {
            DatagramSocket().use { sock ->
                sock.soTimeout = timeoutMs
                val group = InetAddress.getByName("239.255.255.250")
                sock.send(DatagramPacket(probe, probe.size, group, 1900))
                val buf = ByteArray(2048)
                val endAt = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < endAt) {
                    val pkt = DatagramPacket(buf, buf.size)
                    val got = runCatching { sock.receive(pkt); true }.getOrDefault(false)
                    if (!got) break
                    val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val loc = Regex("""(?im)^LOCATION:\s*(\S+)""").find(text)?.groupValues?.getOrNull(1)?.trim()
                    if (!loc.isNullOrBlank()) foundLocations.add(loc)
                }
            }
        }

        foundLocations.mapNotNull { locUrl ->
            runCatching {
                val req = Request.Builder().url(locUrl).get().build()
                DirectDownloader.fastProbeClient.newCall(req).execute().use { resp ->
                    val xml = resp.body?.string().orEmpty()
                    val name = Regex("""<friendlyName>(.*?)</friendlyName>""", RegexOption.IGNORE_CASE)
                        .find(xml)?.groupValues?.getOrNull(1)?.trim()
                        ?: locUrl.substringAfter("://").substringBefore('/')
                    val base = locUrl.substringBefore("/", locUrl).let {
                        val idx = locUrl.indexOf('/', startIndex = 8)
                        if (idx > 0) locUrl.substring(0, idx) else locUrl
                    }
                    val avBlock = Regex("""AVTransport.*?<controlURL>(.*?)</controlURL>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val ctrl = if (avBlock.startsWith("http", true)) avBlock else "$base/${avBlock.trimStart('/')}"
                    if (avBlock.isBlank()) null else DlnaRendererDevice(name, locUrl, ctrl)
                }
            }.getOrNull()
        }
    }

    suspend fun castMediaUrl(device: DlnaRendererDevice, mediaUrl: String, title: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val escapedUrl = mediaUrl.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                val setUriSoap = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                      <s:Body>
                        <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                          <InstanceID>0</InstanceID>
                          <CurrentURI>$escapedUrl</CurrentURI>
                          <CurrentURIMetaData></CurrentURIMetaData>
                        </u:SetAVTransportURI>
                      </s:Body>
                    </s:Envelope>
                """.trimIndent()

                val setReq = Request.Builder()
                    .url(device.controlUrl)
                    .post(setUriSoap.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                    .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI\"")
                    .build()
                DirectDownloader.fastProbeClient.newCall(setReq).execute().use { resp ->
                    check(resp.isSuccessful) { "DLNA SetAVTransportURI HTTP ${resp.code}" }
                }

                val playSoap = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                      <s:Body>
                        <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                          <InstanceID>0</InstanceID>
                          <Speed>1</Speed>
                        </u:Play>
                      </s:Body>
                    </s:Envelope>
                """.trimIndent()
                val playReq = Request.Builder()
                    .url(device.controlUrl)
                    .post(playSoap.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                    .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#Play\"")
                    .build()
                DirectDownloader.fastProbeClient.newCall(playReq).execute().use { resp ->
                    check(resp.isSuccessful) { "DLNA Play HTTP ${resp.code}" }
                }
            }
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(
    visible: Boolean,
    exoPlayer: ExoPlayer?,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val isAr = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val sessionId = exoPlayer?.audioSessionId ?: 0
    val eqController = remember(sessionId) { VeloEqualizerController(sessionId) }
    val bandLevels = remember { mutableStateListOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f) }
    var selectedPreset by remember { mutableStateOf(EqualizerPreset.FLAT) }

    DisposableEffect(eqController) {
        onDispose { eqController.release() }
    }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = if (isAr) "معادل الصوت (5 نطاقات)" else "5-Band Equalizer",
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            EqualizerPreset.entries.forEach { preset ->
                VeloChip(
                    label = if (isAr) preset.labelAr else preset.labelEn,
                    selected = selectedPreset == preset,
                    onClick = {
                        selectedPreset = preset
                        eqController.applyPreset(preset)
                        preset.gainsPct.forEachIndexed { idx, v -> bandLevels[idx] = v }
                    },
                    modifier = Modifier.testTag("eq_preset_${preset.name.lowercase(Locale.US)}")
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        for (i in 0 until eqController.numBands) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = eqController.bandCenterLabel(i),
                    style = VeloDS.type.monoTabular,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(0.24f)
                )
                VeloSlider(
                    value = bandLevels[i],
                    onValueChange = { v ->
                        bandLevels[i] = v
                        eqController.applyBandFraction(i, v)
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(0.76f)
                )
            }
        }
    }
}

@Composable
fun CastDevicesSheet(
    visible: Boolean,
    mediaTitle: String,
    mediaUrl: String,
    onStatusMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val isAr = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<DlnaRendererDevice>>(emptyList()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible, refreshTick) {
        if (visible) {
            scanning = true
            devices = DlnaCastManager.discoverRenderers()
            scanning = false
        }
    }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = if (isAr) "البث إلى التلفاز (DLNA / Smart TV)" else "Cast to TV (DLNA / UPnP)",
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        if (scanning) {
            VeloBentoCard(
                tone = VeloCardTone.Low,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VeloCircularProgress(size = 24.dp, strokeWidth = 2.5.dp, color = colors.accent)
                    Text(
                        text = if (isAr) "جاري البحث عن الأجهزة على نفس الشبكة…" else "Scanning local Wi-Fi for DLNA/UPnP TVs…",
                        style = VeloDS.type.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else if (devices.isEmpty()) {
            VeloEmptyState(
                icon = VeloIcons.Desktop,
                title = if (isAr) "لم يتم العثور على شاشات DLNA" else "No DLNA renderers found",
                subtitle = if (isAr) "تأكد من اتصال التلفاز بنفس شبكة الواي فاي." else "Make sure your TV is on the same Wi-Fi network.",
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)) {
                devices.forEach { dev ->
                    VeloBentoCard(
                        tone = VeloCardTone.Elevated,
                        onClick = {
                            scope.launch {
                                val res = DlnaCastManager.castMediaUrl(dev, mediaUrl, mediaTitle)
                                onStatusMessage(
                                    if (res.isSuccess) {
                                        if (isAr) "تم البث إلى ${dev.friendlyName}" else "Casting to ${dev.friendlyName}"
                                    } else {
                                        res.exceptionOrNull()?.message ?: "Cast failed"
                                    }
                                )
                                onDismiss()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dev.friendlyName,
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = dev.locationUrl,
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        VeloButton(
            text = if (isAr) "إعادة الفحص" else "Rescan Network",
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = { refreshTick++ },
            modifier = Modifier.testTag("dlna_rescan_button")
        )
    }
}
