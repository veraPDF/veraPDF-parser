/*
 * This file is part of veraPDF Parser, a module of the veraPDF project.
 * Copyright (c) 2015-2026, veraPDF Consortium <info@verapdf.org>
 * All rights reserved.
 *
 * veraPDF Parser is free software: you can redistribute it and/or modify
 * it under the terms of either:
 *
 * The GNU General public license GPLv3+.
 * You should have received a copy of the GNU General public license as the LICENSE.GPL file in the root of the source
 * tree.  If not, see http://www.gnu.org/licenses/ or
 * https://www.gnu.org/licenses/gpl-3.0.en.html.
 *
 * The Mozilla Public License MPLv2+.
 * You should have received a copy of the MPL license as the LICENSE.MPL file in the root of the source
 * tree.  If not, you can obtain one at http://mozilla.org/MPL/2.0/.
 */
package org.verapdf.as.filters.io;

import org.junit.Test;
import org.verapdf.as.io.ASInputStream;
import org.verapdf.as.io.ASMemoryInStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class ASBufferedInFilterTest {

    @Test
    public void initializeReadsPastPartialReads() throws IOException {
        byte[] expected = new byte[350];
        for (int i = 0; i < expected.length; i++) {
            expected[i] = (byte) i;
        }

        try (ASBufferedInFilter input = new ASBufferedInFilter(partialReads(expected, 7), 64)) {
            input.initialize();
            assertArrayEquals(expected, readFully(input));
        }
    }

    @Test
    public void addToBufferCopiesOnlyBytesActuallyRead() throws IOException {
        byte[] expected = "partial buffer input".getBytes(StandardCharsets.US_ASCII);
        try (ASBufferedInFilter input = new ASBufferedInFilter(partialReads(expected, 3), 64)) {
            assertEquals(expected.length, input.addToBuffer(expected.length));
            assertEquals(expected.length, input.getBufferEnd());
            byte[] actual = new byte[expected.length];
            assertEquals(expected.length, input.bufferPopArray(actual, actual.length));
            assertArrayEquals(expected, actual);
        }
    }

    @Test
    public void getStreamUntilTokenHandlesPartialReads() throws IOException {
        byte[] prefix = "prefix-".getBytes(StandardCharsets.US_ASCII);
        byte[] token = "1234567890123456789012345678901234567890".getBytes(StandardCharsets.US_ASCII);
        byte[] trailing = "-trailing".getBytes(StandardCharsets.US_ASCII);
        byte[] source = concatenate(prefix, token, trailing);
        byte[] expected = concatenate(prefix, token);

        try (ASBufferedInFilter input = new ASBufferedInFilter(partialReads(source, 3), 64)) {
            input.initialize();
            try (ASInputStream stream = input.getStreamUntilToken(token)) {
                assertArrayEquals(expected, readFully(stream));
            }
        }
    }

    private static byte[] readFully(ASInputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = input.read(buffer, buffer.length)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static ASInputStream partialReads(byte[] content, int maxRead) {
        return new ASMemoryInStream(content) {
            @Override
            public int read(byte[] buffer, int size) throws IOException {
                return super.read(buffer, Math.min(size, maxRead));
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                byte[] partial = new byte[Math.min(length, maxRead)];
                int read = super.read(partial, partial.length);
                if (read > 0) {
                    System.arraycopy(partial, 0, buffer, offset, read);
                }
                return read;
            }
        };
    }

    private static byte[] concatenate(byte[]... arrays) {
        int length = Arrays.stream(arrays).mapToInt(array -> array.length).sum();
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] array : arrays) {
            System.arraycopy(array, 0, result, offset, array.length);
            offset += array.length;
        }
        return result;
    }
}
