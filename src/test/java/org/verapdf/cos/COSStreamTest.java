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

import org.junit.Test;
import org.verapdf.as.ASAtom;
import org.verapdf.as.io.ASInputStream;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.cos.filters.COSFilterASCII85Decode;
import org.verapdf.cos.filters.COSFilterASCIIHexDecode;
import org.verapdf.cos.filters.COSFilterFlateDecode;
import org.verapdf.cos.filters.COSPredictorDecode;
import org.verapdf.cos.filters.RunLengthDecode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

/**
 * @author Sergey Shemyakov
 */
public class COSStreamTest {

    private static final String SAMPLE_DATA = "Just some generic data";

    @Test
    public void test() throws IOException {
        byte[] asciiHexData = "4a75737420736f6d652067656e657269632064617461".getBytes(StandardCharsets.ISO_8859_1);    //"Just some generic data" in hex form
        ASInputStream asciiHexStream = new ASMemoryInStream(asciiHexData);
        COSObject cosStream = COSStream.construct(asciiHexStream);
        cosStream.setKey(ASAtom.FILTER, COSName.construct(ASAtom.ASCII_HEX_DECODE));
        ((COSStream) cosStream.get()).setFilters(new COSFilters(COSName.construct(ASAtom.FLATE_DECODE)));
        byte[] buf = new byte[100];
        int read = cosStream.getData(COSStream.FilterFlags.DECODE).read(buf, 100);
        String message = new String(Arrays.copyOf(buf, read), StandardCharsets.ISO_8859_1);
        assertEquals(SAMPLE_DATA, message);
    }

    @Test
    public void testAscii85DecodesPartialUnderlyingReads() throws IOException {
        byte[] expected = new byte[6000];
        new Random(1672).nextBytes(expected);
        byte[] ascii85 = encodeAscii85(expected);
        ASMemoryInStream partialReads = new ASMemoryInStream(ascii85) {
            private int readCalls;

            @Override
            public int read(byte[] buffer, int size) throws IOException {
                int maxRead = readCalls++ == 0 ? size : Math.min(size, 37);
                return super.read(buffer, maxRead);
            }
        };
        try (ASInputStream decoded = new COSFilterASCII85Decode(partialReads)) {
            byte[] actual = readFully(decoded);
            assertEquals(expected.length, actual.length);
            assertArrayEquals(expected, actual);
            assertEquals(-1, decoded.read());
        }
    }

    @Test
    public void testAscii85FilterChainCanBeReset() throws IOException {
        byte[] encoded = "GaurJc,n'4!!XtU'`~>".getBytes(StandardCharsets.US_ASCII);
        try (ASInputStream decoded = new COSFilterFlateDecode(
                new COSFilterASCII85Decode(new ASMemoryInStream(encoded)))) {
            byte[] output = new byte[5];
            assertEquals(5, decoded.read(output));
            assertEquals("hello", new String(output, StandardCharsets.US_ASCII));

            decoded.reset();

            assertEquals(5, decoded.read(output));
            assertEquals("hello", new String(output, StandardCharsets.US_ASCII));
        }
    }

    @Test
    public void testAsciiHexFilterCanBeReset() throws IOException {
        byte[] encoded = "6869>".getBytes(StandardCharsets.US_ASCII);
        try (ASInputStream decoded = new COSFilterASCIIHexDecode(new ASMemoryInStream(encoded))) {
            byte[] output = new byte[2];
            assertEquals(1, decoded.read(output, 1));
            assertEquals('h', output[0]);

            decoded.reset();

            assertEquals(2, decoded.read(output));
            assertEquals("hi", new String(output, StandardCharsets.US_ASCII));
        }
    }

    @Test
    public void testPredictorFilterCanBeReset() throws IOException {
        byte[] encoded = {2, 1, 2, 2, 1, 1};
        COSDictionary decodeParams = (COSDictionary) COSDictionary.construct().get();
        decodeParams.setIntegerKey(ASAtom.PREDICTOR, 12);
        decodeParams.setIntegerKey(ASAtom.COLUMNS, 2);
        try (ASInputStream decoded = new COSPredictorDecode(
                new ASMemoryInStream(encoded), decodeParams)) {
            byte[] expected = {1, 2, 2, 3};
            assertArrayEquals(expected, readFully(decoded));

            decoded.reset();

            assertArrayEquals(expected, readFully(decoded));
        }
    }

    @Test
    public void testRunLengthFilterCanBeResetWithPendingBytes() throws IOException {
        byte[] encoded = {4, 'h', 'e', 'l', 'l', 'o', (byte) 128};
        try (ASInputStream decoded = new RunLengthDecode(new ASMemoryInStream(encoded))) {
            byte[] output = new byte[5];
            assertEquals(2, decoded.read(output, 2));
            assertEquals("he", new String(output, 0, 2, StandardCharsets.US_ASCII));

            decoded.reset();

            assertEquals(5, decoded.read(output));
            assertEquals("hello", new String(output, StandardCharsets.US_ASCII));
        }
    }

    private static byte[] encodeAscii85(byte[] input) {
        StringBuilder encoded = new StringBuilder();
        for (int offset = 0; offset < input.length; offset += 4) {
            int length = Math.min(4, input.length - offset);
            long value = 0;
            for (int i = 0; i < 4; i++) {
                value = (value << 8) | (i < length ? input[offset + i] & 0xFF : 0);
            }
            if (length == 4 && value == 0) {
                encoded.append('z');
                continue;
            }
            char[] group = new char[5];
            for (int i = 4; i >= 0; i--) {
                group[i] = (char) ('!' + value % 85);
                value /= 85;
            }
            encoded.append(group, 0, length + 1);
        }
        encoded.append("~>");
        return encoded.toString().getBytes(StandardCharsets.US_ASCII);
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

}
