/*
 * This file is part of veraPDF Parser, a module of the veraPDF project.
 * Copyright (c) 2015-2026, veraPDF Consortium <info@verapdf.org>
 * All rights reserved.
 *
 * veraPDF Parser is free software: you can redistribute it and/or modify
 * it under the terms of either:
 *
 * The GNU General public license GPLv3+.
 * You should have received a copy of the GNU General Public License
 * along with veraPDF Parser as the LICENSE.GPL file in the root of the source
 * tree.  If not, see http://www.gnu.org/licenses/ or
 * https://www.gnu.org/licenses/gpl-3.0.en.html.
 *
 * The Mozilla Public License MPLv2+.
 * You should have received a copy of the Mozilla Public License along with
 * veraPDF Parser as the LICENSE.MPL file in the root of the source tree.
 * If a copy of the MPL was not distributed with this file, you can obtain one at
 * http://mozilla.org/MPL/2.0/.
 */
package org.verapdf.io;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.verapdf.exceptions.ResourceLimitExceededException;
import org.verapdf.pd.PDDocument;
import org.verapdf.tools.IntReference;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.DeflaterOutputStream;

/**
 * A document that cannot be opened leaves no open file behind, whatever the reason is.
 */
public class ReaderSourceClosedTest {

    private static final int LIMIT = 4096;
    private static final int OBJECTS = 2000;

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private Integer previousLimit;

    @Before
    public void rememberLimit() {
        previousLimit = SeekableInputStream.getMaxStreamSize();
    }

    @After
    public void resetLimit() {
        SeekableInputStream.setMaxStreamSize(previousLimit == null ? -1 : previousLimit);
    }

    @Test
    public void aCrossReferenceStreamOverTheLimitClosesTheSource() throws IOException {
        SeekableInputStream.setMaxStreamSize(LIMIT);
        InternalInputStream source = new InternalInputStream(document());
        Assert.assertThrows(ResourceLimitExceededException.class, () -> new PDDocument(source));
        Assert.assertThrows(IOException.class, source::read);
    }

    /** The streams parsed so far share the file with the source; it is released when the last of them is closed. */
    @Test
    public void aCrossReferenceStreamOverTheLimitReleasesTheFile() throws IOException {
        SeekableInputStream.setMaxStreamSize(LIMIT);
        File file = document();
        try (RandomAccessFile handle = new RandomAccessFile(file, "r")) {
            InternalInputStream source = new InternalInputStream(handle, 0, Long.MAX_VALUE, new IntReference(),
                    file.getAbsolutePath(), false);
            Assert.assertThrows(ResourceLimitExceededException.class, () -> new PDDocument(source));
            Assert.assertFalse(handle.getFD().valid());
        }
    }

    @Test
    public void theSourceOfAnOpenDocumentStaysOpen() throws IOException {
        InternalInputStream source = new InternalInputStream(document());
        PDDocument document = new PDDocument(source);
        try {
            Assert.assertEquals(1, document.getNumberOfPages());
            source.seek(0);
            Assert.assertEquals('%', source.read());
        } finally {
            document.close();
        }
    }

    /** A document whose cross-reference stream has more decoded data than the limit allows. */
    private File document() throws IOException {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        String[] objects = {"<</Type/Catalog/Pages 2 0 R>>", "<</Type/Pages/Kids[3 0 R]/Count 1>>",
                "<</Type/Page/Parent 2 0 R/MediaBox[0 0 100 100]>>"};
        byte[] entries = new byte[OBJECTS * 4];
        pdf.write(ascii("%PDF-1.7\n"));
        for (int i = 0; i < objects.length; i++) {
            setOffset(entries, i + 1, pdf.size());
            pdf.write(ascii((i + 1) + " 0 obj\n" + objects[i] + "\nendobj\n"));
        }
        int start = pdf.size();
        setOffset(entries, 4, start);
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(entries);
        }
        pdf.write(ascii("4 0 obj\n<</Type/XRef/W[1 2 1]/Size " + OBJECTS + "/Root 1 0 R/Filter/FlateDecode/Length "
                + compressed.size() + ">>\nstream\n"));
        pdf.write(compressed.toByteArray());
        pdf.write(ascii("\nendstream\nendobj\nstartxref\n" + start + "\n%%EOF\n"));
        File file = folder.newFile();
        Files.write(file.toPath(), pdf.toByteArray());
        return file;
    }

    private static void setOffset(byte[] entries, int number, int offset) {
        entries[number * 4] = 1;
        entries[number * 4 + 1] = (byte) (offset >> 8);
        entries[number * 4 + 2] = (byte) offset;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
