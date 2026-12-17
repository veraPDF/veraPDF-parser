/*
 * This file is part of veraPDF Parser, a module of the veraPDF project.
 * Copyright (c) 2015-2026, veraPDF Consortium <info@verapdf.org>
 * All rights reserved.
 *
 * veraPDF Parser is free software: you can redistribute it and/or modify
 * it under the terms of either the GNU GPLv3+ or the Mozilla Public License
 * MPLv2+. See LICENSE.GPL and LICENSE.MPL in the root of the source tree.
 */
package org.verapdf.external;

import org.junit.Assert;
import org.junit.Test;
import org.verapdf.as.io.ASMemoryInStream;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class JPEG2000Test {

    @Test
    public void greyWithOpacityHasOneColorChannel() throws IOException {
        JPEG2000 image = parse(2, 21, null, definitions(0, 1), null, null);
        Assert.assertEquals(Long.valueOf(1), image.getNumberOfColorChannels());
        Assert.assertEquals(Long.valueOf(22), image.getBitDepth());
        Assert.assertEquals(Boolean.TRUE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void differentOpacityDepthDoesNotMakeColorDepthsUnequal() throws IOException {
        JPEG2000 image = parse(4, 255, new byte[]{19, 19, 19, 17},
                definitions(0, 0, 0, 2), null, null);
        Assert.assertEquals(Long.valueOf(3), image.getNumberOfColorChannels());
        Assert.assertEquals(Boolean.TRUE, image.getBPCCBoxPresent());
        Assert.assertEquals(Long.valueOf(18), image.getMinComponentBitDepth());
        Assert.assertEquals(Long.valueOf(20), image.getMaxComponentBitDepth());
        Assert.assertEquals(Boolean.TRUE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void differentColorDepthsAreDetected() throws IOException {
        JPEG2000 image = parse(4, 255, new byte[]{19, 18, 19, 17},
                definitions(0, 0, 0, 1), null, null);
        Assert.assertEquals(Boolean.FALSE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void signedBitDepthIsDecodedWithoutSignBit() throws IOException {
        JPEG2000 image = parse(3, 0x93, null, null, null, null);
        Assert.assertEquals(Long.valueOf(20), image.getBitDepth());
        Assert.assertEquals(Long.valueOf(20), image.getMinComponentBitDepth());
        Assert.assertEquals(Boolean.TRUE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void signedComponentDepthsAndOutOfRangeOpacityArePreserved() throws IOException {
        JPEG2000 image = parse(2, 255, new byte[]{(byte) 0x93, 38}, definitions(0, 1), null, null);
        Assert.assertEquals(Long.valueOf(1), image.getNumberOfColorChannels());
        Assert.assertEquals(Long.valueOf(20), image.getMinComponentBitDepth());
        Assert.assertEquals(Long.valueOf(39), image.getMaxComponentBitDepth());
        Assert.assertEquals(Boolean.TRUE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void withoutChannelDefinitionAllComponentsAreColors() throws IOException {
        JPEG2000 image = parse(3, 255, new byte[]{19, 19, 18}, null, null, null);
        Assert.assertEquals(Long.valueOf(3), image.getNumberOfColorChannels());
        Assert.assertEquals(Boolean.FALSE, image.getColorChannelBitDepthsEqual());
    }

    @Test
    public void componentMappingAndPaletteDefineChannelDepths() throws IOException {
        byte[] mapping = {0, 0, 1, 0, 0, 0, 1, 1, 0, 0, 1, 2, 0, 1, 0, 0};
        JPEG2000 image = parse(2, 255, new byte[]{7, 17}, definitions(0, 0, 0, 1),
                mapping, new byte[]{0, 1, 3, 19, 19, 19, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        Assert.assertEquals(Long.valueOf(3), image.getNumberOfColorChannels());
        Assert.assertEquals(Boolean.TRUE, image.getColorChannelBitDepthsEqual());
        Assert.assertEquals(Long.valueOf(8), image.getMinComponentBitDepth());
        Assert.assertEquals(Long.valueOf(18), image.getMaxComponentBitDepth());
    }

    @Test
    public void incompleteBitDepthBoxIsNotReportedAsValid() throws IOException {
        JPEG2000 image = parse(3, 255, new byte[]{19, 19}, null, null, null);
        Assert.assertNull(image.getColorChannelBitDepthsEqual());
        Assert.assertNull(image.getMinComponentBitDepth());
        Assert.assertEquals(Boolean.TRUE, image.getBPCCBoxPresent());
        Assert.assertEquals(Long.valueOf(0), image.getNumberOfColorChannels());
    }

    @Test
    public void invalidChannelDefinitionDoesNotAssumeColors() throws IOException {
        JPEG2000 image = parse(2, 7, null, definitions(0, 3), null, null);
        Assert.assertNull(image.getColorChannelBitDepthsEqual());
        Assert.assertNull(image.getMaxComponentBitDepth());
        Assert.assertEquals(Long.valueOf(0), image.getNumberOfColorChannels());
    }

    private static JPEG2000 parse(int count, int bpc, byte[] bpcc, byte[] cdef,
                                  byte[] cmap, byte[] pclr) throws IOException {
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        ByteArrayOutputStream imageHeader = new ByteArrayOutputStream();
        DataOutputStream fields = new DataOutputStream(imageHeader);
        fields.writeInt(1);
        fields.writeInt(1);
        fields.writeShort(count);
        fields.writeByte(bpc);
        fields.write(new byte[]{7, 0, 0});
        box(header, "ihdr", imageHeader.toByteArray());
        if (bpcc != null) {
            box(header, "bpcc", bpcc);
        }
        if (cdef != null) {
            box(header, "cdef", cdef);
        }
        if (cmap != null) {
            box(header, "cmap", cmap);
        }
        if (pclr != null) {
            box(header, "pclr", pclr);
        }
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        box(data, "jP  ", new byte[]{13, 10, (byte) 0x87, 10});
        box(data, "jp2h", header.toByteArray());
        try (ASMemoryInStream stream = new ASMemoryInStream(data.toByteArray())) {
            return JPEG2000.fromStream(stream);
        }
    }

    private static byte[] definitions(int... types) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeShort(types.length);
        for (int i = 0; i < types.length; i++) {
            data.writeShort(i);
            data.writeShort(types[i]);
            data.writeShort(types[i] == 0 ? i + 1 : 0);
        }
        return bytes.toByteArray();
    }

    private static void box(ByteArrayOutputStream target, String type, byte[] content) throws IOException {
        DataOutputStream data = new DataOutputStream(target);
        data.writeInt(content.length + 8);
        data.write(type.getBytes(StandardCharsets.US_ASCII));
        data.write(content);
    }
}
