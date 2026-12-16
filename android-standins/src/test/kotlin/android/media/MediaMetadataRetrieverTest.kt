package android.media

import org.junit.Assert.assertNull
import org.junit.Test

/** Video extractors read a stream's size to label it; here every key is unknown, as for a file without it. */
class MediaMetadataRetrieverTest {
    @Test
    fun everyKeyIsUnknown() {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource("https://cdn.example/video.mp4", mapOf("Referer" to "https://example.org/"))
        assertNull(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
        retriever.release()
    }
}
