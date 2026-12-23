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

    fun isToggleBars(payload: String): Boolean {
        if (payload.length > 256 || !payload.contains("\"toggleBars\"")) return false
        return runCatching {
            JSONObject(payload).optInt("toggleBars") == 1
        }.getOrDefault(false)
    }

    /**
     * Puts a 3D green button on every downloadable item that is on screen,
     * and notifies the app when the user taps a genuinely empty area of the page.
     * [siteModeJs] sets `mode` ("files" or "pages") and `pageMarks`.
     */
    fun script(siteModeJs: String): String = """
        (function() {
            if (!document) return;
            function post(obj) {
                var p = JSON.stringify(obj);
                if (window.__veloBridge) window.__veloBridge.postMessage(p);
                else if (window.__veloCompat) window.__veloCompat.report(p);
            }
            if (!window.__veloTapBars) {
                window.__veloTapBars = true;
                var sx = 0, sy = 0, st = 0, tapSeq = 0, moved = false, multiTouch = false;
                var hadPreventedTouch = false, hadEditingFocus = false, lastScrollAt = 0;
                var interactiveTags = {
                    A:1, BUTTON:1, INPUT:1, TEXTAREA:1, SELECT:1, OPTION:1, OPTGROUP:1,
                    LABEL:1, SUMMARY:1, DETAILS:1, VIDEO:1, AUDIO:1, IFRAME:1, FRAME:1,
                    EMBED:1, OBJECT:1, CANVAS:1, SVG:1, IMG:1, PICTURE:1, SOURCE:1,
                    TRACK:1, MAP:1, AREA:1, DIALOG:1, MENU:1, MENUITEM:1, FORM:1, FIELDSET:1
                };
                var interactiveRoles = {
                    button:1, link:1, menuitem:1, menuitemcheckbox:1, menuitemradio:1,
                    tab:1, tabpanel:1, checkbox:1, 'switch':1, radio:1, option:1,
                    listbox:1, combobox:1, slider:1, spinbutton:1, textbox:1,
                    searchbox:1, dialog:1, alertdialog:1, gridcell:1, treeitem:1, scrollbar:1
                };
                var interactiveAttrs = [
                    'href', 'onclick', 'onmousedown', 'onmouseup', 'ontouchstart', 'ontouchend',
                    'onpointerdown', 'onpointerup', 'jsaction', 'jscontroller', 'data-action',
                    'data-click', 'data-href', 'data-url', 'data-velo-mark', 'aria-haspopup',
                    'aria-expanded', 'aria-pressed', 'aria-selected', 'aria-checked', 'aria-controls'
                ];
                var customInteractiveRe = /(ytp-|ytm-|player|video-player|video-js|jwplayer|plyr|vjs-|html5-video|controls|control-bar|scrubber|seek|play-btn|pause-btn|overlay|popup|modal|dropdown|toolbar|bottom-sheet|snackbar|toast|ad-showing)/i;
                var customTagRe = /^(YTD|YTM|TP-YT|YT)-/i;
                var customTagHintRe = /(BUTTON|LINK|TAB|MENU|CHIP|SLIDER|TOGGLE|PLAYER|CONTROL|VIDEO|REEL|THUMB|OVERLAY|POPUP|DIALOG|SHEET|HEADER|NAV)/i;

                function isEditableEl(el) {
                    if (!el || el.nodeType !== 1) return false;
                    var tag = el.tagName;
                    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
                    return !!el.isContentEditable;
                }
                function deepElementsFromPoint(x, y) {
                    var seen = [];
                    function collectFromRoot(root) {
                        if (!root || typeof root.elementsFromPoint !== 'function') return;
                        var list;
                        try { list = root.elementsFromPoint(x, y); } catch (e) { return; }
                        for (var i = 0; i < list.length; i++) {
                            var node = list[i];
                            if (seen.indexOf(node) === -1) {
                                seen.push(node);
                                if (node.shadowRoot) collectFromRoot(node.shadowRoot);
                            }
                        }
                    }
                    collectFromRoot(document);
                    return seen;
                }
                function isInteractiveOrMediaNode(el) {
                    if (!el || el.nodeType !== 1) return false;
                    var tag = el.tagName || '';
                    if (interactiveTags[tag]) return true;
                    if (el.id === '__velo_layer') return true;
                    if (customTagRe.test(tag) || (tag.indexOf('-') >= 0 && customTagHintRe.test(tag))) {
                        return true;
                    }
                    if (el.isContentEditable) return true;
                    var ce = el.getAttribute && el.getAttribute('contenteditable');
                    if (ce !== null && ce !== 'false') return true;
                    var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
                    if (role && interactiveRoles[role]) return true;
                    for (var i = 0; i < interactiveAttrs.length; i++) {
                        if (el.hasAttribute && el.hasAttribute(interactiveAttrs[i])) return true;
                    }
                    if (el.hasAttribute && el.hasAttribute('tabindex')) {
                        var ti = parseInt(el.getAttribute('tabindex'), 10);
                        if (!isNaN(ti) && ti >= 0) return true;
                    }
                    if (el !== document.body && el !== document.documentElement) {
                        var idAndClass = (el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '');
                        if (idAndClass && customInteractiveRe.test(idAndClass)) return true;
                        try {
                            var cs = window.getComputedStyle && window.getComputedStyle(el);
                            if (cs && (cs.cursor === 'pointer' || cs.cursor === 'text' || cs.cursor === 'grab' || cs.cursor === 'grabbing')) {
                                return true;
                            }
                        } catch (e) {}
                    }
                    return false;
                }
                function isInsideMediaPlayerRect(x, y) {
                    try {
                        var mediaNodes = document.querySelectorAll(
                            'video, audio, iframe, embed, object, .html5-video-player, #movie_player, #player, #player-container-id, ytm-player, ytd-player, [class*="html5-video"], [class*="player-controls"], [class*="video-player"]'
                        );
                        for (var i = 0; i < mediaNodes.length; i++) {
                            var r = mediaNodes[i].getBoundingClientRect();
                            if (r.width >= 8 && r.height >= 8 &&
                                x >= r.left - 6 && x <= r.right + 6 &&
                                y >= r.top - 6 && y <= r.bottom + 6) {
                                return true;
                            }
                        }
                    } catch (e) {}
                    return false;
                }
                function mediaSnapshot() {
                    var out = [];
                    try {
                        var m = document.querySelectorAll('video, audio');
                        for (var i = 0; i < m.length; i++) {
                            out.push((m[i].paused ? '1' : '0') + (m[i].muted ? '1' : '0') + '|' + (m[i].ended ? '1' : '0') + '|' + (m[i].currentSrc || ''));
                        }
                    } catch (e) {}
                    return out.join(';');
                }
                function isTrulyEmptyArea(ev, x, y) {
                    if (document.fullscreenElement || document.webkitFullscreenElement) return false;
                    if (isInsideMediaPlayerRect(x, y)) return false;
                    try {
                        var sel = window.getSelection && window.getSelection();
                        if (sel && String(sel).trim().length > 0) return false;
                    } catch (e) {}
                    if (ev.composedPath) {
                        var path = ev.composedPath();
                        for (var i = 0; i < path.length; i++) {
                            if (isInteractiveOrMediaNode(path[i])) return false;
                        }
                    }
                    var cur = ev.target;
                    while (cur && cur.nodeType === 1) {
                        if (isInteractiveOrMediaNode(cur)) return false;
                        cur = cur.parentElement;
                    }
                    var stack = deepElementsFromPoint(x, y);
                    for (var j = 0; j < stack.length; j++) {
                        if (isInteractiveOrMediaNode(stack[j])) return false;
                    }
                    return true;
                }
                function onDown(ev) {
                    if (ev.touches && ev.touches.length > 1) { multiTouch = true; return; }
                    if (ev.pointerType && ev.isPrimary === false) { multiTouch = true; return; }
                    var pt = ev.touches && ev.touches[0] ? ev.touches[0] : ev;
                    sx = pt.clientX || 0;
                    sy = pt.clientY || 0;
                    st = Date.now();
                    tapSeq++;
                    moved = false;
                    multiTouch = false;
                    hadPreventedTouch = !!ev.defaultPrevented;
                    hadEditingFocus = isEditableEl(document.activeElement);
                }
                function onMove(ev) {
                    if (ev.touches && ev.touches.length > 1) { multiTouch = true; return; }
                    if (moved) return;
                    var pt = ev.touches && ev.touches[0] ? ev.touches[0] : ev;
                    var dx = (pt.clientX || 0) - sx;
                    var dy = (pt.clientY || 0) - sy;
                    if ((dx * dx + dy * dy) > 36) moved = true;
                }
                function onTouchEnd(ev) {
                    if (ev.defaultPrevented) hadPreventedTouch = true;
                }
                window.addEventListener('scroll', function() { lastScrollAt = Date.now(); }, { passive: true, capture: true });
                document.addEventListener('pointerdown', onDown, { passive: true, capture: true });
                document.addEventListener('pointermove', onMove, { passive: true, capture: true });
                document.addEventListener('touchstart', onDown, { passive: true, capture: true });
                document.addEventListener('touchmove', onMove, { passive: true, capture: true });
                document.addEventListener('touchend', onTouchEnd, { passive: true, capture: true });
                document.addEventListener('click', function(ev) {
                    if (moved || multiTouch || hadPreventedTouch || hadEditingFocus) return;
                    if (ev.defaultPrevented || ev.button > 0) return;
                    var now = Date.now();
                    if (st > 0 && now - st > 380) return;
                    if (now - lastScrollAt < 260) return;
                    var x = typeof ev.clientX === 'number' && ev.clientX > 0 ? ev.clientX : sx;
                    var y = typeof ev.clientY === 'number' && ev.clientY > 0 ? ev.clientY : sy;
                    if (!isTrulyEmptyArea(ev, x, y)) return;

                    var mySeq = tapSeq;
                    var href0 = location.href;
                    var scroll0 = window.scrollY + ':' + window.scrollX;
                    var active0 = document.activeElement;
                    var media0 = mediaSnapshot();
                    var stack0 = deepElementsFromPoint(x, y);
                    var top0 = stack0[0] || null;
                    var stackLen0 = stack0.length;

                    setTimeout(function() {
                        if (tapSeq !== mySeq) return;
                        if (document.fullscreenElement || document.webkitFullscreenElement) return;
                        if (Date.now() - lastScrollAt < 260) return;
                        if (location.href !== href0) return;
                        if ((window.scrollY + ':' + window.scrollX) !== scroll0) return;
                        if (document.activeElement !== active0 && isEditableEl(document.activeElement)) return;
                        if (mediaSnapshot() !== media0) return;
                        if (isInsideMediaPlayerRect(x, y)) return;
                        var stack1 = deepElementsFromPoint(x, y);
                        if (stack1.length !== stackLen0 || (stack1[0] || null) !== top0) return;
                        try {
                            var sel = window.getSelection && window.getSelection();
                            if (sel && String(sel).trim().length > 0) return;
                        } catch (e) {}
                        post({ toggleBars: 1 });
                    }, 95);
                }, { passive: true, capture: false });
            }
            if (window.__veloMarks) return;
            window.__veloMarks = true;
            var mode = 'files', pageLinks = '', pageMarks = true;
            $siteModeJs
            var files = /\.(zip|rar|7z|pdf|apk|torrent|mp4|webm|mkv|mov|mp3|m4a|wav|flac|ogg|jpe?g|png|gif|webp)(\?|#|${'$'})/i;
            var layer = null, pool = [];
            function ensureStyle() {
                if (document.getElementById('__velo_mark_css')) return;
                var style = document.createElement('style');
                style.id = '__velo_mark_css';
                style.textContent =
                    '@keyframes __veloMarkPulse{0%,100%{transform:translateY(0) scale(1)}50%{transform:translateY(-1.5px) scale(1.04)}}' +
                    'button.__velo_mark_btn{position:fixed;width:36px;height:36px;padding:0;margin:0;border:0;' +
                    'border-radius:12px;background:linear-gradient(180deg,#63D80A 0%,#58CC02 100%);color:#fff;' +
                    'font:900 19px/33px system-ui,-apple-system,sans-serif;text-align:center;' +
                    'box-shadow:0 3px 0 #46A302,inset 0 2px 0 rgba(255,255,255,0.28),0 4px 10px rgba(70,163,2,0.28);' +
                    'z-index:2147483647;pointer-events:auto;cursor:pointer;touch-action:manipulation;' +
                    'animation:__veloMarkPulse 2.8s ease-in-out infinite;transition:transform 90ms ease,box-shadow 90ms ease;}' +
                    'button.__velo_mark_btn:active{animation:none;transform:translateY(2.5px) scale(0.96);' +
                    'box-shadow:0 1px 0 #46A302,inset 0 1px 0 rgba(255,255,255,0.22);}' +
                    '@media (prefers-reduced-motion:reduce){button.__velo_mark_btn{animation:none;transition:none;}}';
                (document.head || document.documentElement).appendChild(style);
            }
            function send(item) {
                post({ mark: 1, url: item.url, type: item.type, title: item.title });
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
                b.className = '__velo_mark_btn';
                b.setAttribute('data-velo-mark', '1');
                b.textContent = '\u2193';
                b.setAttribute('aria-label', 'Download');
                b.style.animationDelay = ((n % 5) * 0.24) + 's';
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
                    ensureStyle();
                    if (!layer || !layer.isConnected) {
                        layer = document.createElement('div');
                        layer.id = '__velo_layer';
                        layer.setAttribute('data-velo-mark', '1');
                        layer.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none';
                        document.documentElement.appendChild(layer);
                        pool = [];
                    }
                    var items = collect(), i;
                    for (i = 0; i < items.length; i++) {
                        var b = button(i), r = items[i].r;
                        b.__item = items[i];
                        b.style.left = Math.max(4, Math.min(innerWidth - 40, r.right - 40)) + 'px';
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
