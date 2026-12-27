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
package org.verapdf.cos;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.verapdf.as.ASAtom;
import org.verapdf.as.io.ASInputStream;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.exceptions.ResourceLimitExceededException;
import org.verapdf.io.InternalInputStream;
import org.verapdf.io.SeekableInputStream;
import org.verapdf.parser.PDFStreamParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.DeflaterOutputStream;

/**
 * The maximum stream size holds for every stream that is decoded, also for one that is read without seeking in it, such
 * as the content of a page or an XMP package.
 */
public class COSStreamLimitTest {

    private static final int LIMIT = 4096;

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private Integer previousLimit;

    @Before
    public void setLimit() {
        previousLimit = SeekableInputStream.getMaxStreamSize();
        SeekableInputStream.setMaxStreamSize(LIMIT);
    }

    @After
    public void resetLimit() {
        SeekableInputStream.setMaxStreamSize(previousLimit == null ? -1 : previousLimit);
    }

    @Test
    public void aLargerStreamIsAnExceededLimit() throws IOException {
        try (ASInputStream data = compressed(LIMIT + 1).getData(COSStream.FilterFlags.DECODE)) {
            Assert.assertThrows(ResourceLimitExceededException.class, () -> readAll(data));
        }
    }

    @Test
    public void aStreamOfTheMaximumSizeIsReadAsOftenAsNeeded() throws IOException {
        try (ASInputStream data = compressed(LIMIT).getData(COSStream.FilterFlags.DECODE)) {
            Assert.assertEquals(LIMIT, readAll(data));
            data.reset();
            Assert.assertEquals(LIMIT, readAll(data));
        }
    }

    @Test
    public void aStreamWithoutFilterCannotGrow() throws IOException {
        COSObject stream = COSStream.construct(new ASMemoryInStream(new byte[LIMIT + 1]));
        try (ASInputStream data = stream.getData(COSStream.FilterFlags.DECODE)) {
            Assert.assertEquals(LIMIT + 1, readAll(data));
        }
    }

    /** A filter nobody knows decodes to nothing for a single read; the limit must not change what a caller gets. */
    @Test
    public void aStreamWithAnUnknownFilterReadsTheSameWithAndWithoutALimit() throws IOException {
        Assert.assertEquals(-1, firstByteOfUnknownFilter());
        SeekableInputStream.setMaxStreamSize(-1);
        Assert.assertEquals(-1, firstByteOfUnknownFilter());
    }

    private static int firstByteOfUnknownFilter() throws IOException {
        COSObject stream = COSStream.construct(new ASMemoryInStream(new byte[]{1, 2, 3}));
        stream.setNameKey(ASAtom.FILTER, ASAtom.getASAtom("Unknown"));
        try (ASInputStream data = stream.getData(COSStream.FilterFlags.DECODE)) {
            return data.read();
        }
    }

    /** A single read counts like any other. */
    @Test
    public void singleReadsReachTheLimitToo() throws IOException {
        try (ASInputStream data = compressed(LIMIT + 1).getData(COSStream.FilterFlags.DECODE)) {
            for (int i = 0; i < LIMIT; i++) {
                Assert.assertEquals(' ', data.read());
            }
            Assert.assertThrows(ResourceLimitExceededException.class, data::read);
        }
    }

    @Test
    public void theContentOfAPageIsNoException() throws IOException {
        try (ASInputStream data = compressed(LIMIT + 1).getData(COSStream.FilterFlags.DECODE);
             PDFStreamParser parser = new PDFStreamParser(data)) {
            Assert.assertThrows(ResourceLimitExceededException.class, parser::parseTokens);
        }
    }

    @Test
    public void aParserThatExceedsTheLimitReleasesTheFile() throws IOException {
        assertFileReleased(LIMIT + 1, ResourceLimitExceededException.class);
    }

    /** Here the constructor of the parser fails already, nobody can close a parser that was never created. */
    @Test
    public void aParserThatExceedsTheLimitAtOnceReleasesTheFile() throws IOException {
        SeekableInputStream.setMaxStreamSize(16);
        assertFileReleased(LIMIT, ResourceLimitExceededException.class);
    }

    @Test
    public void aParserThatReadsTheWholeContentReleasesTheFile() throws IOException {
        assertFileReleased(LIMIT, null);
    }

    /** The temporary file of a stream is deleted as soon as nobody uses it any more. */
    private void assertFileReleased(int size, Class<? extends Throwable> failure) throws IOException {
        File file = folder.newFile();
        Files.write(file.toPath(), deflated(size));
        InternalInputStream source = new InternalInputStream(file, true);
        COSObject stream = COSStream.construct(source);
        stream.setNameKey(ASAtom.FILTER, ASAtom.FLATE_DECODE);
        try (ASInputStream data = stream.getData(COSStream.FilterFlags.DECODE);
             PDFStreamParser parser = new PDFStreamParser(data)) {
            parser.parseTokens();
            Assert.assertNull("No failure", failure);
        } catch (ResourceLimitExceededException e) {
            Assert.assertSame(failure, e.getClass());
        }
        Assert.assertTrue(file.exists());
        source.close();
        Assert.assertFalse(file.exists());
    }

    private static int readAll(ASInputStream data) throws IOException {
        byte[] buffer = new byte[1000];
        int size = 0;
        for (int read = data.read(buffer, buffer.length); read > 0; read = data.read(buffer, buffer.length)) {
            size += read;
        }
        return size;
    }

    private static COSObject compressed(int size) throws IOException {
        COSObject stream = COSStream.construct(new ASMemoryInStream(deflated(size)));
        stream.setNameKey(ASAtom.FILTER, ASAtom.FLATE_DECODE);
        return stream;
    }

    private static byte[] deflated(int size) throws IOException {
        byte[] content = new byte[size];
        Arrays.fill(content, (byte) ' ');
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(content);
        }
        return compressed.toByteArray();
    }
}
