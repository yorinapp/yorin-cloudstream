// Yorin stand-in for the Android class of the same name. The extension host reads no media: every key is unknown
// (null, as Android answers for a key a file lacks), so extensions that label a video by its size leave it unlabelled.
package android.media;

import java.util.Map;

public class MediaMetadataRetriever implements AutoCloseable {
    public static final int METADATA_KEY_DURATION = 9;
    public static final int METADATA_KEY_VIDEO_WIDTH = 18;
    public static final int METADATA_KEY_VIDEO_HEIGHT = 19;
    public static final int METADATA_KEY_BITRATE = 20;

    public MediaMetadataRetriever() {
    }

    public void setDataSource(String path) {
    }

    public void setDataSource(String uri, Map<String, String> headers) {
    }

    public String extractMetadata(int keyCode) {
        return null;
    }

    public void release() {
    }

    @Override
    public void close() {
    }
}
