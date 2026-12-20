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

import org.verapdf.cos.COSDocument;
import org.verapdf.cos.xref.COSXRefEntry;
import org.verapdf.cos.xref.COSXRefInfo;
import org.verapdf.cos.xref.COSXRefSection;
import org.verapdf.exceptions.LoopedException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author Maxim Plushchov
 */
public class PDFParserTest {
    private final String xrefPath = "src/test/resources/org/verapdf/parser/xref";

    @Test
    public void testXrefParsing() {
        try {
            PDFParser pdfParser = new PDFParser(xrefPath);
            COSXRefSection section = new COSXRefSection();
            pdfParser.getBaseParser().initializeToken();
            pdfParser.parseXrefTable(section);
            Assert.assertEquals(COSXRefEntry.FIRST_XREF_ENTRY, section.getEntry(0));
        } catch (IOException ex) {
            System.out.println("Parsing error: ");
            ex.printStackTrace();
        }
    }

    @Test
    public void testHybridStreamIgnoresDifferentPrev() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = writeTable(pdf, "");
        long stream = writeStream(pdf, " /Prev 1");
        long last = writeTable(pdf, " /Prev " + first + " /XRefStm " + stream);
        writeEnd(pdf, last);

        assertXrefOffsets(pdf, first, stream, last);
    }

    @Test
    public void testHybridStreamPrevIsIgnoredWhenTableHasNoPrev() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = writeTable(pdf, "");
        long stream = writeStream(pdf, " /Prev " + first);
        long last = writeTable(pdf, " /XRefStm " + stream);
        writeEnd(pdf, last);

        assertXrefOffsets(pdf, stream, last);
    }

    @Test
    public void testStandaloneStreamAfterHybridFollowsPrev() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = writeTable(pdf, "");
        long previousStream = writeStream(pdf, " /Prev " + first);
        long supplementalStream = writeStream(pdf, " /Prev 1");
        long last = writeTable(pdf, " /Prev " + previousStream + " /XRefStm " + supplementalStream);
        writeEnd(pdf, last);

        assertXrefOffsets(pdf, first, previousStream, supplementalStream, last);
    }

    @Test
    public void testStandaloneXRefStreamFollowsPrev() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = writeTable(pdf, "");
        long last = writeStream(pdf, " /Prev " + first);
        writeEnd(pdf, last);

        assertXrefOffsets(pdf, first, last);
    }

    @Test
    public void testHybridTrailerPrevCycleIsDetected() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = pdf.size();
        writeTable(pdf, " /Prev " + first);
        long stream = writeStream(pdf, " /Prev " + first);
        long last = writeTable(pdf, " /Prev " + first + " /XRefStm " + stream);
        writeEnd(pdf, last);

        Assert.assertThrows(LoopedException.class, () -> parseXrefs(pdf));
    }

    @Test
    public void testStandaloneXRefStreamPrevCycleIsDetected() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long stream = pdf.size();
        writeStream(pdf, " /Prev " + stream);
        writeEnd(pdf, stream);

        Assert.assertThrows(LoopedException.class, () -> parseXrefs(pdf));
    }

    @Test
    public void testMultiSectionPrevCycleIsDetected() throws IOException {
        ByteArrayOutputStream pdf = newPdf();
        long first = pdf.size();
        ByteArrayOutputStream firstSection = new ByteArrayOutputStream();
        writeTable(firstSection, " /Prev 0000000000");
        long second = first + firstSection.size();
        writeTable(pdf, " /Prev " + String.format("%010d", second));
        writeTable(pdf, " /Prev " + first);
        writeEnd(pdf, second);

        Assert.assertThrows(LoopedException.class, () -> parseXrefs(pdf));
    }

    private static void assertXrefOffsets(ByteArrayOutputStream pdf, Long... offsets) throws IOException {
        List<COSXRefInfo> infos = parseXrefs(pdf);
        List<Long> actual = new ArrayList<>();
        for (COSXRefInfo info : infos) {
            actual.add(info.getStartXRef());
        }
        Assert.assertEquals(Arrays.asList(offsets), actual);
    }

    private static List<COSXRefInfo> parseXrefs(ByteArrayOutputStream pdf) throws IOException {
        PDFParser parser = new PDFParser(new COSDocument(null), new ByteArrayInputStream(pdf.toByteArray()));
        try {
            parser.getHeader();
            List<COSXRefInfo> infos = new ArrayList<>();
            parser.getXRefInfo(infos);
            return infos;
        } finally {
            parser.closeInputStream();
        }
    }

    private static ByteArrayOutputStream newPdf() {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        write(pdf, "%PDF-1.7\n%test\n");
        return pdf;
    }

    private static long writeTable(ByteArrayOutputStream pdf, String trailerEntries) {
        long offset = pdf.size();
        write(pdf, "xref\n0 1\n0000000000 65535 f \ntrailer\n<</Size 1"
                + trailerEntries + ">>\n");
        return offset;
    }

    private static long writeStream(ByteArrayOutputStream pdf, String trailerEntries) {
        long offset = pdf.size();
        write(pdf, "1 0 obj\n<</Type /XRef /Size 1 /W [1 0 0] /Index [0 1] /Length 1"
                + trailerEntries + ">>\nstream\n");
        pdf.write(0);
        write(pdf, "\nendstream\nendobj\n");
        return offset;
    }

    private static void writeEnd(ByteArrayOutputStream pdf, long offset) {
        write(pdf, "startxref\n" + offset + "\n%%EOF\n");
    }

    private static void write(ByteArrayOutputStream pdf, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.ISO_8859_1);
        pdf.write(bytes, 0, bytes.length);
    }
}
