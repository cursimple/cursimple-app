package org.apache.poi.poifs.nio;

import java.io.IOException;
import java.nio.ByteBuffer;

/** Android compatibility for the desktop POI API. Memo previews use read-only streams. */
public final class CleanerUtil {
    public static final boolean UNMAP_SUPPORTED = false;
    public static final String UNMAP_NOT_SUPPORTED_REASON = "Explicit memory unmapping is unavailable on Android";

    private CleanerUtil() {}

    public static BufferCleaner getCleaner() {
        return null;
    }

    public interface BufferCleaner {
        void freeBuffer(ByteBuffer buffer) throws IOException;
    }
}
