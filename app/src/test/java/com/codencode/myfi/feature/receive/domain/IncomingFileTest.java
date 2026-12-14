package com.codencode.myfi.feature.receive.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayInputStream;

import org.junit.Test;

public class IncomingFileTest {

    @Test
    public void constructor_retainsIncomingFileMetadata() {
        ByteArrayInputStream inputStream = new ByteArrayInputStream(new byte[]{1, 2, 3});

        IncomingFile file = new IncomingFile("photo.jpg", " image/jpeg ", 3, inputStream);

        assertEquals("photo.jpg", file.getOriginalFileName());
        assertEquals("image/jpeg", file.getMimeType());
        assertEquals(3, file.getSizeBytes());
        assertEquals(inputStream, file.getInputStream());
    }

    @Test
    public void constructor_usesFallbacksForMissingOrUnsafeNames() {
        assertEquals("report.pdf", new IncomingFile("../../report.pdf", null, 0,
                new ByteArrayInputStream(new byte[0])).getOriginalFileName());
        assertEquals("received-file", new IncomingFile("..", "   ", 0,
                new ByteArrayInputStream(new byte[0])).getOriginalFileName());
        assertEquals("received-file", new IncomingFile(null, null, 0,
                new ByteArrayInputStream(new byte[0])).getOriginalFileName());
        assertNull(new IncomingFile("file", " ", 0,
                new ByteArrayInputStream(new byte[0])).getMimeType());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_rejectsNegativeSizes() {
        new IncomingFile("file", null, -1, new ByteArrayInputStream(new byte[0]));
    }

    @Test
    public void sanitizeFileName_removesControlCharacters() {
        assertEquals("myfile.txt", IncomingFile.sanitizeFileName("my\0file.txt"));
    }
}
