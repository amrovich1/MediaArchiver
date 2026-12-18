package com.mediaarchiver

import com.mediaarchiver.domain.ArchiveUnpacker
import com.mediaarchiver.engine.DeviceMemoryProfiler
import com.mediaarchiver.engine.GlobalSpeedLimiter
import com.mediaarchiver.engine.HostCircuitBreaker
import com.mediaarchiver.engine.LinkCategory
import com.mediaarchiver.engine.LinkRouter
import com.mediaarchiver.engine.WebDavClient
import com.mediaarchiver.engine.WorkStealingRangeCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineUpgradesUnitTests {

    @Test
    fun `work stealing splits busy segment in half and skips small or finished segments`() {
        val coord = WorkStealingRangeCoordinator(minStealRemainingBytes = 1024L * 1024L)
        val seg1Off = AtomicLong(0L)
        val seg1Done = AtomicBoolean(false)
        coord.registerSlot(id = 1L, startByte = 0L, endByte = 9_999_999L, currentOffset = seg1Off, completed = seg1Done)

        val seg2Off = AtomicLong(10_000_000L)
        val seg2Done = AtomicBoolean(true)
        coord.registerSlot(id = 2L, startByte = 10_000_000L, endByte = 10_500_000L, currentOffset = seg2Off, completed = seg2Done)

        val stolen = coord.tryStealWork()
        assertNotNull(stolen)
        assertEquals(5_000_000L, stolen!!.startByte)
        assertEquals(9_999_999L, stolen.endByte.get())

        // Tiny slot (<1 MiB remaining) should not be split
        val smallCoord = WorkStealingRangeCoordinator(minStealRemainingBytes = 1024L * 1024L)
        smallCoord.registerSlot(
            id = 3L,
            startByte = 0L,
            endByte = 512_000L,
            currentOffset = AtomicLong(100_000L),
            completed = AtomicBoolean(false)
        )
        assertNull(smallCoord.tryStealWork())
    }

    @Test
    fun `host circuit breaker trips on repeated 429 failures and resets on success`() {
        HostCircuitBreaker.resetAll()
        val url = "https://cdn.example.com/file.mp4"
        assertTrue(HostCircuitBreaker.canProceed(url, nowMs = 1000L))

        HostCircuitBreaker.recordFailure(url, httpCode = 429, nowMs = 1000L) // +2
        assertTrue(HostCircuitBreaker.canProceed(url, nowMs = 1001L))

        HostCircuitBreaker.recordFailure(url, httpCode = 429, nowMs = 1002L) // +2 -> 4 >= 3 trips!
        assertFalse(HostCircuitBreaker.canProceed(url, nowMs = 1005L))
        assertTrue(HostCircuitBreaker.cooldownRemainingMs(url, nowMs = 1005L) > 0L)

        HostCircuitBreaker.recordSuccess(url)
        assertTrue(HostCircuitBreaker.canProceed(url, nowMs = 1006L))
    }

    @Test
    fun `device memory profiler caps free vs pro segments cleanly`() {
        assertEquals(1, DeviceMemoryProfiler.recommendedSegments(512_000L, isProActive = true, requestedMax = 16))
        assertEquals(4, DeviceMemoryProfiler.recommendedSegments(5_000_000L, isProActive = true, requestedMax = 12))
        assertEquals(8, DeviceMemoryProfiler.recommendedSegments(100_000_000L, isProActive = false, requestedMax = 16))
        assertEquals(16, DeviceMemoryProfiler.recommendedSegments(100_000_000L, isProActive = true, requestedMax = 16))
    }

    @Test
    fun `global speed limiter stores configured kbps cleanly`() {
        GlobalSpeedLimiter.setGlobalLimitKbps(2048)
        assertEquals(2048, GlobalSpeedLimiter.currentLimitKbps())
        GlobalSpeedLimiter.setGlobalLimitKbps(0)
        assertEquals(0, GlobalSpeedLimiter.currentLimitKbps())
    }

    @Test
    fun `archive unpacker extracts valid zip and blocks zip slip traversal`() {
        val tempRoot = createTempDir("velo_unpack_test")
        try {
            val zipFile = File(tempRoot, "valid.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("docs/readme.txt"))
                zos.write("hello velo".toByteArray())
                zos.closeEntry()
            }
            val destDir = File(tempRoot, "out")
            val summary = ArchiveUnpacker.unpack(zipFile, destDir)
            assertEquals(1, summary.filesExtracted)
            assertEquals("hello velo", File(destDir, "docs/readme.txt").readText())

            var blocked = false
            try {
                ArchiveUnpacker.resolveSafeOutput(
                    rootDir = destDir,
                    canonicalRootWithSep = destDir.canonicalPath + File.separator,
                    entryName = "../../evil.sh"
                )
            } catch (_: IOException) {
                blocked = true
            }
            assertTrue(blocked)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `webdav multistatus parser extracts directories and files`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/remote.php/dav/files/user/Velo/</D:href>
                <D:propstat><D:prop><D:displayname>Velo</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/remote.php/dav/files/user/Velo/movie.mp4</D:href>
                <D:propstat><D:prop><D:displayname>movie.mp4</D:displayname><D:getcontentlength>1048576</D:getcontentlength><D:resourcetype/></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val entries = WebDavClient.parseMultiStatusXml(xml)
        assertEquals(2, entries.size)
        assertTrue(entries[0].isDirectory)
        assertEquals("Velo", entries[0].displayName)
        assertFalse(entries[1].isDirectory)
        assertEquals("movie.mp4", entries[1].displayName)
        assertEquals(1048576L, entries[1].sizeBytes)
    }

    @Test
    fun `link router routes sftp and smb protocols`() {
        assertEquals(LinkCategory.FTP, LinkRouter.classifyLink("sftp://user:pass@nas.local:22/backups/data.tar.gz"))
        assertEquals(LinkCategory.FTP, LinkRouter.classifyLink("smb://nas.local/Media/clip.mp4"))
    }
}
