package com.codencode.myfi.feature.upload.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UploadResultTest {

    @Test
    public void success_containsOriginalAndResolvedFileNames() {
        UploadResult result = UploadResult.success("report.pdf", "report (1).pdf");

        assertTrue(result.isSuccess());
        assertEquals("report.pdf", result.getOriginalFileName());
        assertEquals("report (1).pdf", result.getSavedFileName());
        assertNull(result.getErrorMessage());
    }

    @Test
    public void failure_containsOriginalFileNameAndReason() {
        UploadResult result = UploadResult.failure("report.pdf", "Not enough storage");

        assertFalse(result.isSuccess());
        assertEquals("report.pdf", result.getOriginalFileName());
        assertNull(result.getSavedFileName());
        assertEquals("Not enough storage", result.getErrorMessage());
    }
}
