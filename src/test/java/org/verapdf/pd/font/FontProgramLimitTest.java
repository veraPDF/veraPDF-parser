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
package org.verapdf.pd.font;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.verapdf.as.ASAtom;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.cos.COSDictionary;
import org.verapdf.cos.COSObject;
import org.verapdf.cos.COSStream;
import org.verapdf.exceptions.ResourceLimitExceededException;
import org.verapdf.io.SeekableInputStream;
import org.verapdf.pd.font.truetype.PDTrueTypeFont;
import org.verapdf.pd.font.type1.PDType1Font;
import org.verapdf.tools.StaticResources;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;

/**
 * A font program that exceeds the maximum stream size is an exceeded limit, not a font that is not embedded.
 */
public class FontProgramLimitTest {

    private static final int FONT_PROGRAM_SIZE = 4096;

    private Integer previousLimit;

    @Before
    public void setLimit() {
        previousLimit = SeekableInputStream.getMaxStreamSize();
        SeekableInputStream.setMaxStreamSize(FONT_PROGRAM_SIZE / 2);
        StaticResources.clear();
    }

    @After
    public void resetLimit() {
        SeekableInputStream.setMaxStreamSize(previousLimit == null ? -1 : previousLimit);
        StaticResources.clear();
    }

    @Test
    public void trueTypeFont() throws IOException {
        COSDictionary font = font(ASAtom.TRUE_TYPE, ASAtom.FONT_FILE2);
        Assert.assertThrows(ResourceLimitExceededException.class, () -> new PDTrueTypeFont(font).getFontProgram());
    }

    @Test
    public void type1FontWithCompactProgram() throws IOException {
        COSDictionary font = font(ASAtom.TYPE1, ASAtom.FONT_FILE3);
        Assert.assertThrows(ResourceLimitExceededException.class, () -> new PDType1Font(font).getFontProgram());
    }

    @Test
    public void cidFontWithCompactProgram() throws IOException {
        COSDictionary font = font(ASAtom.CID_FONT_TYPE0, ASAtom.FONT_FILE3);
        Assert.assertThrows(ResourceLimitExceededException.class, () -> new PDCIDFont(font, null).getFontProgram());
    }

    private static COSDictionary font(ASAtom subtype, ASAtom fontFileKey) throws IOException {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(new byte[FONT_PROGRAM_SIZE]);
        }
        COSObject fontFile = COSStream.construct(new ASMemoryInStream(compressed.toByteArray()));
        fontFile.setNameKey(ASAtom.FILTER, ASAtom.FLATE_DECODE);
        if (fontFileKey == ASAtom.FONT_FILE3) {
            fontFile.setNameKey(ASAtom.SUBTYPE,
                    subtype == ASAtom.TYPE1 ? ASAtom.TYPE1C : ASAtom.CID_FONT_TYPE0C);
        }
        COSObject descriptor = COSDictionary.construct(ASAtom.TYPE, ASAtom.FONT_DESC);
        descriptor.setKey(fontFileKey, fontFile);
        COSObject font = COSDictionary.construct(ASAtom.TYPE, ASAtom.FONT);
        font.setNameKey(ASAtom.SUBTYPE, subtype);
        font.setNameKey(ASAtom.BASE_FONT, ASAtom.getASAtom("Test"));
        font.setKey(ASAtom.FONT_DESC, descriptor);
        return (COSDictionary) font.getDirectBase();
    }
}
