package com.codencode.myfi.feature.receive.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class IncomingFileNameResolverTest {

    @Test
    public void withCollisionSuffix_insertsSuffixBeforeFileExtension() {
        assertEquals("report (1).pdf", IncomingFileNameResolver.withCollisionSuffix("report.pdf", 1));
        assertEquals("archive.tar (2).gz", IncomingFileNameResolver.withCollisionSuffix("archive.tar.gz", 2));
    }

    @Test
    public void withCollisionSuffix_handlesNamesWithoutExtensions() {
        assertEquals("README (1)", IncomingFileNameResolver.withCollisionSuffix("README", 1));
        assertEquals(".env (3)", IncomingFileNameResolver.withCollisionSuffix(".env", 3));
    }

    @Test(expected = IllegalArgumentException.class)
    public void withCollisionSuffix_rejectsNonPositiveSequence() {
        IncomingFileNameResolver.withCollisionSuffix("report.pdf", 0);
    }
}
