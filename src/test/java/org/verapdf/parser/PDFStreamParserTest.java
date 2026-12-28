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
package org.verapdf.parser;

import org.junit.Assert;
import org.junit.Test;
import org.verapdf.as.ASAtom;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.cos.COSObject;
import org.verapdf.operator.InlineImageOperator;
import org.verapdf.operator.Operator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class PDFStreamParserTest {

    @Test
    public void commentsImmediatelyFollowingOperatorsAreSkipped() throws IOException {
        try (ASMemoryInStream stream = stream("25 25 200 200 re% comment\n"
                + "f*% comment\rq% comment\r\nQ% comment")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            for (long value : new long[]{25, 25, 200, 200}) {
                Assert.assertEquals(Long.valueOf(value), ((COSObject) parser.parseNextToken()).getInteger());
            }
            assertOperator(parser, "re");
            assertOperator(parser, "f*");
            assertOperator(parser, "q");
            assertOperator(parser, "Q");
            Assert.assertNull(parser.parseNextToken());
        }
    }

    @Test
    public void commentsAfterDifferentOperatorFormsAreSkipped() throws IOException {
        try (ASMemoryInStream stream = stream("d0% comment\nn% comment\nBX% comment\n"
                + "'% comment\nunknown% comment\nQ")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            for (String operator : new String[]{"d0", "n", "BX", "'", "unknown", "Q"}) {
                assertOperator(parser, operator);
            }
            Assert.assertNull(parser.parseNextToken());
        }
    }

    @Test
    public void percentInStringAndEscapedNameRemainsData() throws IOException {
        try (ASMemoryInStream stream = stream("(a%b) Tj%comment\n/Name#25Suffix Do")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            Assert.assertEquals("a%b", ((COSObject) parser.parseNextToken()).getString());
            assertOperator(parser, "Tj");
            Assert.assertEquals("Name%Suffix", ((COSObject) parser.parseNextToken()).getName().getValue());
            assertOperator(parser, "Do");
            Assert.assertNull(parser.parseNextToken());
        }
    }

    @Test
    public void invalidTokenAfterEmbeddedEiDoesNotEndInlineImage() throws IOException {
        try (ASMemoryInStream stream = stream("BI /W 1 /H 1 /BPC 8 /CS /G ID xEI)bad EI Q")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            InlineImageOperator image = (InlineImageOperator) parser.parseNextToken();
            byte[] data = new byte[7];
            Assert.assertEquals(7, image.getImageData().read(data, data.length));
            Assert.assertEquals("xEI)bad", new String(data, StandardCharsets.ISO_8859_1));
            assertOperator(parser, "Q");
            for (java.io.Closeable input : parser.getImageDataStreams()) {
                input.close();
            }
        }
    }

    @Test
    public void inlineImagesDirectlyFollowingEachOtherAreAllRead() throws IOException {
        try (ASMemoryInStream stream = stream("q BI /W 1 /H 1 /BPC 8 /CS /G ID a\nEI BI /W 2 /H 1 /BPC 8 /CS /G ID bc\nEI\n"
                + "BI /W 3 /H 1 /BPC 8 /CS /G ID def\nEI Q")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            assertOperator(parser, "q");
            assertInlineImage(parser, 1, "a");
            assertInlineImage(parser, 2, "bc");
            assertInlineImage(parser, 3, "def");
            assertOperator(parser, "Q");
            Assert.assertNull(parser.parseNextToken());
            Assert.assertEquals(3, parser.getImageDataStreams().size());
            for (java.io.Closeable input : parser.getImageDataStreams()) {
                input.close();
            }
        }
    }

    @Test
    public void idOperatorAfterEmbeddedEiDoesNotEndInlineImage() throws IOException {
        try (ASMemoryInStream stream = stream("BI /W 1 /H 1 /BPC 8 /CS /G ID xEI ID y\nEI Q")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            assertInlineImage(parser, 1, "xEI ID y");
            assertOperator(parser, "Q");
            Assert.assertNull(parser.parseNextToken());
            for (java.io.Closeable input : parser.getImageDataStreams()) {
                input.close();
            }
        }
    }

    @Test
    public void biOperatorWithoutImageParametersAfterEmbeddedEiDoesNotEndInlineImage() throws IOException {
        for (String data : new String[]{"x EI BI y", "x EI BI /W y", "x EI BI /W 1 y", "x EI BI /W 1 BI",
                "x EI BI" + repeat("\0", 600) + "y", "x EI BI (" + repeat("y", 600)}) {
            try (ASMemoryInStream stream = stream("BI /W 9 /H 1 /BPC 8 /CS /G ID " + data + "\nEI Q")) {
                PDFStreamParser parser = new PDFStreamParser(stream);
                assertInlineImage(parser, 9, data);
                assertOperator(parser, "Q");
                Assert.assertNull(parser.parseNextToken());
            }
        }
    }

    @Test
    public void inlineImageWithLargeColorTableDirectlyAfterInlineImageIsRead() throws IOException {
        String table = repeat("7F", 768);
        // the content has to be larger than the buffer of the source
        String data = repeat("data", 768);
        try (ASMemoryInStream stream = stream("BI /W 1 /H 1 /BPC 8 /CS /G ID a\nEI BI /W 2 /H 1 /BPC 8 /CS [/I /RGB 255 <"
                + table + ">] ID " + data + "\nEI Q")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            assertInlineImage(parser, 1, "a");
            assertInlineImage(parser, 2, data);
            assertOperator(parser, "Q");
            Assert.assertNull(parser.parseNextToken());
        }
    }

    @Test
    public void inlineImageBehindLongWhiteSpaceAfterInlineImageIsRead() throws IOException {
        String data = repeat("data", 768);
        try (ASMemoryInStream stream = stream("BI /W 1 /H 1 /BPC 8 /CS /G ID a\nEI" + repeat(" ", 900)
                + "BI /W 2 /H 1 /BPC 8 /CS /G ID " + data + "\nEI Q")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            assertInlineImage(parser, 1, "a");
            assertInlineImage(parser, 2, data);
            assertOperator(parser, "Q");
            Assert.assertNull(parser.parseNextToken());
        }
    }

    @Test(timeout = 30000)
    public void numberSignAtTheEndOfTheContentEndsTheName() throws IOException {
        try (ASMemoryInStream stream = stream("q /a#")) {
            PDFStreamParser parser = new PDFStreamParser(stream);
            assertOperator(parser, "q");
            Assert.assertEquals("a#", ((COSObject) parser.parseNextToken()).getString());
            Assert.assertNull(parser.parseNextToken());
        }
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }

    private static void assertInlineImage(PDFStreamParser parser, long width, String expected) throws IOException {
        InlineImageOperator image = (InlineImageOperator) parser.parseNextToken();
        Assert.assertEquals(Long.valueOf(width), image.getImageParameters().getIntegerKey(ASAtom.W));
        byte[] data = new byte[expected.length() + 16];
        int length = (int) image.getImageData().read(data, data.length);
        Assert.assertEquals(expected, new String(data, 0, length, StandardCharsets.ISO_8859_1));
    }

    private static ASMemoryInStream stream(String content) throws IOException {
        return new ASMemoryInStream(content.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static void assertOperator(PDFStreamParser parser, String expected) throws IOException {
        Assert.assertEquals(expected, ((Operator) parser.parseNextToken()).getOperator());
    }
}
