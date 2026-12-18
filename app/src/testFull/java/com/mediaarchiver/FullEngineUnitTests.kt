package com.mediaarchiver

import com.mediaarchiver.engine.FlavorEngineProvider
import com.mediaarchiver.engine.LinkCategory
import com.mediaarchiver.engine.LinkRouter
import com.mediaarchiver.engine.PinterestParser
import com.mediaarchiver.engine.TwitterResolver
import com.mediaarchiver.security.VeloSecurePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullEngineUnitTests {

    @Test
    fun `full buildConfig flags enable yt-dlp, self-updater, and social resolvers`() {
        assertFalse(BuildConfig.IS_PLAY_EDITION)
        assertTrue(BuildConfig.ENABLE_YTDLP)
        assertTrue(BuildConfig.ENABLE_SELF_UPDATER)
        assertTrue(BuildConfig.ENABLE_SOCIAL_RESOLVERS)
        assertTrue(FlavorEngineProvider.backend.resolvers.isNotEmpty())
    }

    @Test
    fun `linkRouter classifies twitter url in full flavor`() {
        assertEquals(
            LinkCategory.TWITTER_X,
            LinkRouter.classifyLink("https://x.com/user/status/1845678901234567890")
        )
    }

    @Test
    fun `twitter syndication token is deterministic and strips zeroes and dots`() {
        val id = "1850000000000000000"
        val token1 = TwitterResolver.computeSyndicationToken(id)
        val token2 = TwitterResolver.computeSyndicationToken(id)
        assertEquals(token1, token2)
        assertTrue(token1.isNotBlank())
        assertFalse(token1.contains('0'))
        assertFalse(token1.contains('.'))
    }

    @Test
    fun `twitter parser selects highest bitrate mp4 and upgrades twimg to orig`() {
        val syndicationJson = """
            {
              "id_str": "1234567890",
              "text": "Sample tweet video",
              "user": { "screen_name": "velo_app", "name": "Velo" },
              "photos": [
                { "url": "https://pbs.twimg.com/media/AbcDef.jpg?name=small" }
              ],
              "video": {
                "poster": "https://pbs.twimg.com/ext_tw_video_thumb/1.jpg",
                "variants": [
                  { "src": "https://video.twimg.com/vid/pl/master.m3u8", "type": "application/x-mpegURL" },
                  { "src": "https://video.twimg.com/vid/320x180/low.mp4", "type": "video/mp4", "bitrate": 256000 },
                  { "src": "https://video.twimg.com/vid/1280x720/hd.mp4", "type": "video/mp4", "bitrate": 2176000 }
                ]
              }
            }
        """.trimIndent()

        val parsed = TwitterResolver.parseSyndicationOrFxJson(
            rawJson = syndicationJson,
            sourceUrl = "https://x.com/velo_app/status/1234567890",
            fallbackTweetId = "1234567890"
        )
        assertNotNull(parsed)
        assertEquals("Velo (@velo_app)", parsed!!.author)
        assertEquals("https://video.twimg.com/vid/1280x720/hd.mp4", parsed.videoUrl)
        assertEquals(
            listOf("https://pbs.twimg.com/media/AbcDef.jpg?name=orig"),
            parsed.photoUrls
        )
    }

    @Test
    fun `twitter parser handles fxtwitter nested tweet json`() {
        val fxJson = """
            {
              "code": 200,
              "tweet": {
                "id": "9988776655",
                "text": "FxTwitter photo post",
                "author": { "name": "Tester", "screen_name": "tester" },
                "media": {
                  "photos": [
                    { "url": "https://pbs.twimg.com/media/XYZ123.png" }
                  ]
                }
              }
            }
        """.trimIndent()

        val parsed = TwitterResolver.parseSyndicationOrFxJson(
            rawJson = fxJson,
            sourceUrl = "https://twitter.com/tester/status/9988776655"
        )
        assertNotNull(parsed)
        assertEquals("Tester (@tester)", parsed!!.author)
        assertNull(parsed.videoUrl)
        assertEquals(
            listOf("https://pbs.twimg.com/media/XYZ123.png?name=orig"),
            parsed.photoUrls
        )
    }

    @Test
    fun `securePrefs validates known social platform session cookies in full flavor`() {
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("x.com", setOf("guest_id", "auth_token")))
        assertFalse(VeloSecurePrefs.hasRequiredSessionCookie("x.com", setOf("guest_id", "ct0")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("instagram.com", setOf("mid", "sessionid")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("facebook.com", setOf("c_user", "xs")))
        assertFalse(VeloSecurePrefs.hasRequiredSessionCookie("facebook.com", setOf("c_user")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("tiktok.com", setOf("sid_tt")))
    }

    @Test
    fun `pinterest parser extracts pin id, mp4+hls variants preferring highest mp4, and orig image`() {
        assertEquals("987654321", PinterestParser.extractPinId("https://www.pinterest.com/pin/987654321/"))
        val html = """
            <html><head>
            <meta property="og:title" content="Neon Tokyo Wallpaper" />
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"987654321":{"title":"Neon Tokyo Pin","videos":{"video_list":{"V_480P":{"url":"https://v1.pinimg.com/videos/mc/480p/aa/bb/cc.mp4","height":480,"width":270},"V_720P":{"url":"https://v1.pinimg.com/videos/mc/720p/aa/bb/cc.mp4","height":720,"width":405},"V_HLSV4":{"url":"https://v1.pinimg.com/videos/mc/hls/aa/bb/cc.m3u8","height":720},"V_HLSV3_MOBILE":{"url":"https://v1.pinimg.com/videos/mc/hls/aa/bb/cc_mobile.m3u8"}}},"images":{"orig":{"url":"https://i.pinimg.com/originals/11/22/33.jpg"}}}}}}}
            </script>
            </head><body></body></html>
        """.trimIndent()
        val parsed = PinterestParser.parsePinterestHtml(html, "https://www.pinterest.com/pin/987654321/")
        assertNotNull(parsed)
        assertEquals("987654321", parsed!!.pinId)
        assertEquals("https://v1.pinimg.com/videos/mc/720p/aa/bb/cc.mp4", parsed.videoUrl)
        assertFalse(parsed.isHls)
        assertEquals(4, parsed.videoVariants.size)
        assertTrue(parsed.videoVariants.first().isMp4)
        assertEquals(720, parsed.videoVariants.first().height)
        assertTrue(parsed.imageUrls.contains("https://i.pinimg.com/originals/11/22/33.jpg"))
    }

    @Test
    fun `pinterest parser handles hls-only, story pin, carousel, single image, empty response, and iht expMp4`() {
        val hlsOnlyHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"111222333":{"title":"HLS Only Pin","videos":{"video_list":{"V_HLSV4":{"url":"https://v1.pinimg.com/videos/mc/hls/11/22/33.m3u8","height":720},"V_HLSV3_MOBILE":{"url":"https://v1.pinimg.com/videos/mc/hls/11/22/33_m.m3u8"}}}}}}}}
            </script>
        """.trimIndent()
        val hlsPin = PinterestParser.parsePinterestHtml(hlsOnlyHtml, "https://www.pinterest.com/pin/111222333/")
        assertNotNull(hlsPin)
        assertTrue(hlsPin!!.isHls)
        assertEquals("https://v1.pinimg.com/videos/mc/hls/11/22/33.m3u8", hlsPin.videoUrl)
        assertEquals(2, hlsPin.videoVariants.size)

        val storyHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"222333444":{"title":"Idea Story","story_pin_data":{"pages":[{"blocks":[{"type":"story_pin_video_block","video":{"video_list":{"V_EXP7":{"url":"https://v1.pinimg.com/videos/iht/720p/st/or/y.mp4","height":720}}}}]}]}}}}}}
            </script>
        """.trimIndent()
        val storyPin = PinterestParser.parsePinterestHtml(storyHtml, "https://www.pinterest.com/pin/222333444/")
        assertNotNull(storyPin)
        assertEquals("https://v1.pinimg.com/videos/iht/720p/st/or/y.mp4", storyPin!!.videoUrl)
        assertFalse(storyPin.isHls)

        val singleImgHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"333444555":{"title":"Artwork","images":{"236x":{"url":"https://i.pinimg.com/236x/aa/bb/cc.jpg"},"orig":{"url":"https://i.pinimg.com/originals/aa/bb/cc_real_orig.png"}}}}}}}
            </script>
        """.trimIndent()
        val imgPin = PinterestParser.parsePinterestHtml(singleImgHtml, "https://www.pinterest.com/pin/333444555/")
        assertNotNull(imgPin)
        assertNull(imgPin!!.videoUrl)
        assertEquals(listOf("https://i.pinimg.com/originals/aa/bb/cc_real_orig.png"), imgPin.imageUrls)

        val noOrigImgHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"333444556":{"title":"ThumbOnly","images":{"236x":{"url":"https://i.pinimg.com/236x/dd/ee/ff.jpg"}}}}}}}
            </script>
        """.trimIndent()
        assertNull(PinterestParser.parsePinterestHtml(noOrigImgHtml, "https://www.pinterest.com/pin/333444556/"))

        val carouselHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"444555666":{"title":"Carousel Set","carousel_data":{"carousel_slots":[{"images":{"orig":{"url":"https://i.pinimg.com/originals/c1.jpg"}}},{"images":{"orig":{"url":"https://i.pinimg.com/originals/c2.jpg"}}}]}}}}}}
            </script>
        """.trimIndent()
        val carouselPin = PinterestParser.parsePinterestHtml(carouselHtml, "https://www.pinterest.com/pin/444555666/")
        assertNotNull(carouselPin)
        assertEquals(
            listOf("https://i.pinimg.com/originals/c1.jpg", "https://i.pinimg.com/originals/c2.jpg"),
            carouselPin!!.imageUrls
        )

        assertNull(PinterestParser.parsePinterestHtml("", "https://www.pinterest.com/pin/999/"))
        assertNull(PinterestParser.parsePinterestHtml("<html><body>No media</body></html>", "https://www.pinterest.com/pin/999/"))

        val expMp4Html = """
            <html><body>
              <script>window.__DATA__ = {"v":"https:\/\/v1.pinimg.com\/videos\/iht\/expMp4\/ab\/cd\/ef_720w.mp4?tag=1"};</script>
            </body></html>
        """.trimIndent()
        val expPin = PinterestParser.parsePinterestHtml(expMp4Html, "https://www.pinterest.com/pin/555666777/")
        assertNotNull(expPin)
        assertEquals("https://v1.pinimg.com/videos/iht/expMp4/ab/cd/ef_720w.mp4?tag=1", expPin!!.videoUrl)
        assertFalse(expPin.isHls)
        assertTrue(expPin.videoVariants.first().isMp4)
    }
}
