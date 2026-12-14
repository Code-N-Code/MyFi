package com.codencode.myfi.feature.receive.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReceiveResultTest {

    @Test
    public void success_containsOriginalAndResolvedFileNames() {
        ReceiveResult result = ReceiveResult.success("report.pdf", "report (1).pdf");

        assertTrue(result.isSuccess());
        assertEquals("report.pdf", result.getOriginalFileName());
        assertEquals("report (1).pdf", result.getSavedFileName());
        assertNull(result.getErrorMessage());
    }

    @Test
    public void failure_containsOriginalFileNameAndReason() {
        ReceiveResult result = ReceiveResult.failure("report.pdf", "Not enough storage");

        assertFalse(result.isSuccess());
        assertEquals("report.pdf", result.getOriginalFileName());
        assertNull(result.getSavedFileName());
        assertEquals("Not enough storage", result.getErrorMessage());
    }
}
