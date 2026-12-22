package com.mediaarchiver.ui.screens

import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import com.mediaarchiver.engine.SniffedMediaItem
import org.json.JSONObject

/** A tap on one of the on-page download markers. */
internal data class BrowserMark(val url: String, val type: String, val title: String) {
    fun toCaptured(pageUrl: String, pageTitle: String): CapturedBrowserMedia {
        val viaPage = type == "page"
        val kind = when (type) {
            "video", "page" -> SniffMediaKind.VIDEO
            "audio" -> SniffMediaKind.AUDIO
            else -> SniffMediaKind.ARCHIVE_OR_DOC
        }
        val pathExt = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
            .substringAfterLast('.', "").lowercase()
        val ext = pathExt.takeIf { it.length in 2..5 } ?: when (type) {
            "image" -> "jpg"
            "audio" -> "m4a"
            "video" -> "mp4"
            else -> "bin"
        }
        val base = title.ifBlank { pageTitle }.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(72)
            .ifBlank { "velo_${System.currentTimeMillis() % 100_000}" }
        val mime = if (viaPage) "" else
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        return CapturedBrowserMedia(
            item = SniffedMediaItem(
                url = url,
                fileName = if (viaPage) base else "$base.$ext",
                mimeType = mime,
                referer = pageUrl
            ),
            kind = kind,
            normalizedKey = VeloBrowserEngine.normalizeDedupeKey(url),
            viaPage = viaPage,
            keepName = type != "video" && type != "audio"
        )
    }
}

/** A download the page started by itself. */
internal fun pageStartedDownload(
    url: String,
    disposition: String?,
    mime: String?,
    length: Long,
    pageUrl: String
): CapturedBrowserMedia {
    val cleanMime = mime.orEmpty().substringBefore(';').trim()
    val name = URLUtil.guessFileName(url, disposition, cleanMime.ifBlank { null })
    val kind = when {
        cleanMime.startsWith("video/") -> SniffMediaKind.VIDEO
        cleanMime.startsWith("audio/") -> SniffMediaKind.AUDIO
        else -> SniffMediaKind.ARCHIVE_OR_DOC
    }
    return CapturedBrowserMedia(
        item = SniffedMediaItem(url = url, fileName = name, mimeType = cleanMime, referer = pageUrl),
        kind = kind,
        normalizedKey = VeloBrowserEngine.normalizeDedupeKey(url),
        probedSizeBytes = length.takeIf { it > 0L },
        keepName = true
    )
}

internal object BrowserMarkers {
    fun parse(payload: String): BrowserMark? {
        if (payload.length > 8192 || !payload.contains("\"mark\"")) return null
        return runCatching {
            val json = JSONObject(payload)
            val url = json.optString("url").trim()
            if (json.optInt("mark") != 1 || !(url.startsWith("http://") || url.startsWith("https://"))) null
            else BrowserMark(url, json.optString("type"), json.optString("title").trim().take(120))
        }.getOrNull()
    }

    /**
     * Puts a round button on every downloadable item that is on screen.
     * [siteModeJs] sets `mode` ("files" or "pages") and `pageMarks`.
     */
    fun script(siteModeJs: String): String = """
        (function() {
            if (window.__veloMarks || !document) return;
            window.__veloMarks = true;
            var mode = 'files', pageLinks = '', pageMarks = true;
            $siteModeJs
            var files = /\.(zip|rar|7z|pdf|apk|torrent|mp4|webm|mkv|mov|mp3|m4a|wav|flac|ogg|jpe?g|png|gif|webp)(\?|#|${'$'})/i;
            var layer = null, pool = [];
            function send(item) {
                var p = JSON.stringify({ mark: 1, url: item.url, type: item.type, title: item.title });
                if (window.__veloBridge) window.__veloBridge.postMessage(p);
                else if (window.__veloCompat) window.__veloCompat.report(p);
            }
            function http(u) { return typeof u === 'string' && /^https?:/i.test(u) && u.length < 6000; }
            function collect() {
                var out = [], seen = {};
                function add(el, url, type, title) {
                    if (out.length >= 40 || !http(url) || seen[url]) return;
                    var r = el.getBoundingClientRect();
                    if (r.width < 24 || r.height < 12 || r.bottom < 0 || r.top > innerHeight ||
                        r.right < 0 || r.left > innerWidth) return;
                    seen[url] = 1;
                    out.push({ r: r, url: url, type: type, title: (title || '').trim().slice(0, 100) });
                }
                var i, el, list;
                if (mode === 'pages') {
                    list = document.querySelectorAll(pageLinks);
                    for (i = 0; i < list.length; i++) {
                        el = list[i];
                        if (el.getBoundingClientRect().height >= 60)
                            add(el, el.href, 'page', el.getAttribute('aria-label') || el.title);
                    }
                    list = document.querySelectorAll('video');
                    if (/\/(watch|shorts\/)/.test(location.pathname)) {
                        for (i = 0; i < list.length; i++) add(list[i], location.href, 'page', document.title);
                    }
                    return out;
                }
                list = document.querySelectorAll('video, audio');
                for (i = 0; i < list.length; i++) {
                    el = list[i];
                    var src = el.currentSrc || el.src ||
                        (el.querySelector('source') && el.querySelector('source').src) || '';
                    var type = el.tagName === 'AUDIO' ? 'audio' : 'video';
                    if (http(src) && !/\.(m3u8|mpd)(\?|${'$'})/i.test(src)) add(el, src, type, el.title);
                    else if (pageMarks && src && window.top === window) add(el, location.href, 'page', document.title);
                }
                list = document.querySelectorAll('a[href]');
                for (i = 0; i < list.length; i++) {
                    el = list[i];
                    if (el.hasAttribute('download') || files.test(el.href))
                        add(el, el.href, /\.(jpe?g|png|gif|webp)(\?|#|${'$'})/i.test(el.href) ? 'image' : 'file',
                            el.getAttribute('download') || '');
                }
                list = document.images;
                for (i = 0; i < list.length; i++) {
                    el = list[i];
                    if (el.naturalWidth >= 300 && el.width >= 150 && el.height >= 120)
                        add(el, el.currentSrc || el.src, 'image', el.alt);
                }
                return out;
            }
            function button(n) {
                if (pool[n]) return pool[n];
                var b = document.createElement('button');
                b.type = 'button';
                b.textContent = '\u2193';
                b.setAttribute('aria-label', 'Download');
                b.style.cssText = 'position:fixed;width:34px;height:34px;padding:0;margin:0;border:0;' +
                    'border-radius:12px;background:#58CC02;color:#fff;font:bold 20px/32px sans-serif;' +
                    'box-shadow:0 3px 0 #46A302;z-index:2147483647;pointer-events:auto';
                b.addEventListener('click', function(e) {
                    e.preventDefault(); e.stopPropagation();
                    if (b.__item) send(b.__item);
                }, true);
                layer.appendChild(b);
                pool[n] = b;
                return b;
            }
            function draw() {
                try {
                    if (!document.body) return;
                    if (!layer || !layer.isConnected) {
                        layer = document.createElement('div');
                        layer.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647';
                        document.documentElement.appendChild(layer);
                        pool = [];
                    }
                    var items = collect(), i;
                    for (i = 0; i < items.length; i++) {
                        var b = button(i), r = items[i].r;
                        b.__item = items[i];
                        b.style.left = Math.max(4, Math.min(innerWidth - 38, r.right - 38)) + 'px';
                        b.style.top = Math.max(4, r.top + 4) + 'px';
                        b.style.display = 'block';
                    }
                    for (; i < pool.length; i++) pool[i].style.display = 'none';
                } catch (e) {}
            }
            var pending = false;
            function later() {
                if (pending) return;
                pending = true;
                setTimeout(function() { pending = false; draw(); }, 120);
            }
            addEventListener('scroll', later, true);
            addEventListener('resize', later);
            setInterval(draw, 1200);
            later();
        })();
    """
}
