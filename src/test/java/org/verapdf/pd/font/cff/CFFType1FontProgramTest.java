/*
 * This file is part of veraPDF Parser, a module of the veraPDF project.
 * Copyright (c) 2015-2026, veraPDF Consortium <info@verapdf.org>
 * All rights reserved.
 *
 * veraPDF Parser is free software: you can redistribute it and/or modify
 * it under the terms of either the GNU GPLv3+ or the Mozilla Public License
 * MPLv2+. See LICENSE.GPL and LICENSE.MPL in the root of the source tree.
 */
package org.verapdf.pd.font.cff;

import org.junit.Assert;
import org.junit.Test;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.tools.StaticResources;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class CFFType1FontProgramTest {

    @Test
    public void supplementsResolveSidThroughCustomCharsets() throws IOException {
        for (int charsetFormat = 0; charsetFormat <= 2; charsetFormat++) {
            for (int encodingFormat = 0; encodingFormat <= 1; encodingFormat++) {
                CFFType1FontProgram font = font(encodingFormat, charsetFormat, 391);
                Assert.assertEquals("customGlyph", font.getGlyphName(174));
                Assert.assertEquals(600f, font.getWidth(174), 0.01f);
                Assert.assertEquals("customGlyph", font.getEncoding()[174]);
                Assert.assertEquals("space", font.getGlyphName(65));
                Assert.assertEquals(200f, font.getWidth(65), 0.01f);
                Assert.assertEquals(".notdef", font.getGlyphName(42));
                Assert.assertEquals(100f, font.getWidth(42), 0.01f);
            }
        }
    }

    @Test
    public void supplementResolvesPredefinedCharset() throws IOException {
        CFFType1FontProgram font = font(0, -1, 2);
        Assert.assertEquals("exclam", font.getGlyphName(174));
        Assert.assertEquals(400f, font.getWidth(174), 0.01f);
    }

    @Test
    public void missingSupplementSidMapsToNotdef() throws IOException {
        CFFType1FontProgram font = font(0, 0, 1234);
        Assert.assertEquals(".notdef", font.getGlyphName(174));
        Assert.assertEquals(100f, font.getWidth(174), 0.01f);
    }

    private static CFFType1FontProgram font(int encodingFormat, int charsetFormat, int supplementSid)
            throws IOException {
        ByteArrayOutputStream encoding = new ByteArrayOutputStream();
        DataOutputStream enc = new DataOutputStream(encoding);
        enc.writeByte(encodingFormat | 0x80);
        enc.writeByte(1);
        enc.writeByte(65);
        if (encodingFormat == 1) {
            enc.writeByte(0);
        }
        enc.writeByte(1);
        enc.writeByte(174);
        enc.writeShort(supplementSid);

        ByteArrayOutputStream charset = new ByteArrayOutputStream();
        DataOutputStream cs = new DataOutputStream(charset);
        if (charsetFormat >= 0) {
            cs.writeByte(charsetFormat);
            if (charsetFormat == 0) {
                cs.writeShort(1);
                cs.writeShort(2);
                cs.writeShort(391);
            } else {
                cs.writeShort(1);
                if (charsetFormat == 1) {
                    cs.writeByte(1);
                } else {
                    cs.writeShort(1);
                }
                cs.writeShort(391);
                if (charsetFormat == 1) {
                    cs.writeByte(0);
                } else {
                    cs.writeShort(0);
                }
            }
        }

        int encodingOffset = 18;
        int charsetOffset = encodingOffset + encoding.size();
        int stringsOffset = charsetOffset + charset.size();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        dictOffset(out, encodingOffset, 16);
        dictOffset(out, charsetFormat < 0 ? 0 : charsetOffset, 15);
        dictOffset(out, stringsOffset, 17);
        out.write(encoding.toByteArray());
        out.write(charset.toByteArray());
        out.writeShort(4);
        out.writeByte(1);
        out.write(new byte[]{1, 3, 6, 9, 12});
        for (int width : new int[]{100, 200, 400, 600}) {
            if (width <= 107) {
                out.writeByte(width + 139);
            } else {
                int adjusted = width - 108;
                out.writeByte(247 + adjusted / 256);
                out.writeByte(adjusted % 256);
            }
            out.writeByte(14);
        }
        return createFont(bytes);
    }

    private static CFFType1FontProgram createFont(ByteArrayOutputStream bytes) throws IOException {
        byte[] name = "customGlyph".getBytes(StandardCharsets.US_ASCII);
        CFFIndex definedNames = new CFFIndex(1, 0, new int[]{1, name.length + 1}, name);
        StaticResources.clear();
        CFFType1FontProgram font = new CFFType1FontProgram(new ASMemoryInStream(bytes.toByteArray()),
                definedNames, CFFIndex.getEmptyIndex(), 0, 18, null, true);
        font.parseFont();
        return font;
    }

    private static void dictOffset(DataOutputStream out, int offset, int operator) throws IOException {
        out.writeByte(29);
        out.writeInt(offset);
        out.writeByte(operator);
    }
}
