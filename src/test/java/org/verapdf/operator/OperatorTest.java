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
package org.verapdf.operator;

import org.junit.Assert;
import org.junit.Test;
import org.verapdf.parser.Operators;

public class OperatorTest {

    @Test
    public void knownOperatorsAreShared() {
        for (String name : Operators.operators) {
            boolean inlineImage = "BI".equals(name) || "ID".equals(name);
            Operator operator = Operator.getOperator(name);
            Assert.assertEquals(name, operator.getOperator());
            Assert.assertEquals(name, inlineImage, operator != Operator.getOperator(name));
        }
    }

    @Test
    public void unknownOperatorsAreNotKept() {
        Operator operator = Operator.getOperator("unknown");
        Assert.assertEquals("unknown", operator.getOperator());
        Assert.assertNotSame(operator, Operator.getOperator("unknown"));
    }
}
