package com.codencode.myfi.feature.upload.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UploadFileNameResolverTest {

    @Test
    public void withCollisionSuffix_insertsSuffixBeforeFileExtension() {
        assertEquals("report (1).pdf", UploadFileNameResolver.withCollisionSuffix("report.pdf", 1));
        assertEquals("archive.tar (2).gz", UploadFileNameResolver.withCollisionSuffix("archive.tar.gz", 2));
    }

    @Test
    public void withCollisionSuffix_handlesNamesWithoutExtensions() {
        assertEquals("README (1)", UploadFileNameResolver.withCollisionSuffix("README", 1));
        assertEquals(".env (3)", UploadFileNameResolver.withCollisionSuffix(".env", 3));
    }

    @Test(expected = IllegalArgumentException.class)
    public void withCollisionSuffix_rejectsNonPositiveSequence() {
        UploadFileNameResolver.withCollisionSuffix("report.pdf", 0);
    }
}
