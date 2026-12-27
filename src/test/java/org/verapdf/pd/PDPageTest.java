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
package org.verapdf.pd;

import org.junit.Test;
import org.verapdf.as.ASAtom;
import org.verapdf.cos.COSArray;
import org.verapdf.cos.COSDictionary;
import org.verapdf.cos.COSDocument;
import org.verapdf.cos.COSIndirect;
import org.verapdf.cos.COSInteger;
import org.verapdf.cos.COSKey;
import org.verapdf.cos.COSObject;
import org.verapdf.exceptions.LoopedException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class PDPageTest {

    @Test(timeout = 2000)
    public void detectsSelfReferencingParent() {
        COSDocument document = new COSDocument(null);
        COSObject page = indirectDictionary(document, 1);
        COSObject parent = indirectDictionary(document, 2);
        page.setKey(ASAtom.PARENT, parent);
        parent.setKey(ASAtom.PARENT, reference(document, 2));
        page.setKey(ASAtom.MEDIA_BOX, box(100));

        PDPage pdPage = new PDPage(page);
        assertThrows(LoopedException.class, pdPage::getCOSCropBox);
        assertThrows(LoopedException.class, pdPage::getCropBox);
        assertThrows(LoopedException.class, pdPage::getRotation);
        assertNotNull(pdPage.getCOSMediaBox());
    }

    @Test(timeout = 2000)
    public void detectsMultiNodeParentCycle() {
        COSDocument document = new COSDocument(null);
        COSObject page = indirectDictionary(document, 1);
        COSObject first = indirectDictionary(document, 2);
        COSObject second = indirectDictionary(document, 3);
        page.setKey(ASAtom.PARENT, first);
        first.setKey(ASAtom.PARENT, second);
        second.setKey(ASAtom.PARENT, reference(document, 2));

        PDPage pdPage = new PDPage(page);
        assertThrows(LoopedException.class, pdPage::getCOSMediaBox);
        assertThrows(LoopedException.class, pdPage::getCOSCropBox);
        assertThrows(LoopedException.class, pdPage::getRotation);
    }

    @Test(timeout = 2000)
    public void returnsValuesFoundBeforeParentCycle() {
        COSDocument document = new COSDocument(null);
        COSObject page = indirectDictionary(document, 1);
        COSObject parent = indirectDictionary(document, 2);
        page.setKey(ASAtom.PARENT, parent);
        parent.setKey(ASAtom.PARENT, reference(document, 2));
        parent.setKey(ASAtom.MEDIA_BOX, box(100));
        parent.setKey(ASAtom.CROP_BOX, box(50));
        parent.setIntegerKey(ASAtom.ROTATE, 90);

        PDPage pdPage = new PDPage(page);
        assertArrayEquals(new double[]{0, 0, 100, 100}, pdPage.getMediaBox(), 0);
        assertArrayEquals(new double[]{0, 0, 50, 50}, pdPage.getCropBox(), 0);
        assertEquals(Long.valueOf(90), pdPage.getRotation());
    }

    @Test
    public void inheritsClosestValuesAndFallsBackWhenAbsent() {
        COSObject page = COSDictionary.construct();
        COSObject parent = COSDictionary.construct();
        COSObject grandparent = COSDictionary.construct();
        page.setKey(ASAtom.PARENT, parent);
        parent.setKey(ASAtom.PARENT, grandparent);
        parent.setKey(ASAtom.MEDIA_BOX, box(100));
        grandparent.setKey(ASAtom.MEDIA_BOX, box(200));
        grandparent.setIntegerKey(ASAtom.ROTATE, 90);

        PDPage pdPage = new PDPage(page);
        assertArrayEquals(new double[]{0, 0, 100, 100}, pdPage.getMediaBox(), 0);
        assertArrayEquals(new double[]{0, 0, 100, 100}, pdPage.getCropBox(), 0);
        assertEquals(Long.valueOf(90), pdPage.getRotation());
        parent.setIntegerKey(ASAtom.ROTATE, 180);
        assertEquals(Long.valueOf(180), pdPage.getRotation());
        page.setKey(ASAtom.CROP_BOX, box(50));
        assertArrayEquals(new double[]{0, 0, 50, 50}, pdPage.getCropBox(), 0);
    }

    @Test
    public void invalidAndMissingValuesKeepExistingDefaults() {
        COSObject page = COSDictionary.construct();
        COSObject parent = COSDictionary.construct();
        page.setKey(ASAtom.PARENT, parent);
        parent.setKey(ASAtom.MEDIA_BOX, box(100));
        parent.setIntegerKey(ASAtom.ROTATE, 90);
        page.setKey(ASAtom.MEDIA_BOX, COSInteger.construct(1));
        page.setKey(ASAtom.ROTATE, box(50));

        PDPage pdPage = new PDPage(page);
        assertNull(pdPage.getCOSMediaBox());
        assertNull(pdPage.getCOSCropBox());
        assertEquals(Long.valueOf(0), pdPage.getRotation());
        assertEquals(Long.valueOf(0), new PDPage(COSDictionary.construct()).getRotation());
    }

    private static COSObject indirectDictionary(COSDocument document, int number) {
        document.setObject(new COSKey(number, 0), COSDictionary.construct());
        return reference(document, number);
    }

    private static COSObject reference(COSDocument document, int number) {
        return COSIndirect.construct(new COSKey(number, 0), document);
    }

    private static COSObject box(double size) {
        return COSArray.construct(4, new double[]{0, 0, size, size});
    }
}
