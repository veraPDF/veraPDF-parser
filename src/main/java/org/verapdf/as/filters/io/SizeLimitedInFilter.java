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
package org.verapdf.as.filters.io;

import org.verapdf.as.filters.ASInFilter;
import org.verapdf.as.io.ASInputStream;
import org.verapdf.exceptions.ResourceLimitExceededException;

import java.io.IOException;

/**
 * Passes the data of a stream on up to a maximum size. A stream that has more data is an exceeded resource limit, it
 * is never cut off.
 */
public class SizeLimitedInFilter extends ASInFilter {

    private final int maxSize;
    private long size = 0;

    /**
     * @param inputStream the stream to read
     * @param maxSize     the maximum number of bytes it may have
     */
    public SizeLimitedInFilter(ASInputStream inputStream, int maxSize) {
        super(inputStream);
        this.maxSize = maxSize;
    }

    /** Asks the stream itself: one with an unknown filter answers a single read differently from a read of many. */
    @Override
    public int read() throws IOException {
        int value = getInputStream().read();
        if (value != -1) {
            count(1);
        }
        return value;
    }

    @Override
    public int read(byte[] buffer, int size) throws IOException {
        return count(super.read(buffer, size));
    }

    @Override
    public int skip(int size) throws IOException {
        return count(super.skip(size));
    }

    @Override
    public void reset() throws IOException {
        super.reset();
        this.size = 0;
    }

    private int count(int bytes) {
        if (bytes > 0) {
            this.size += bytes;
            if (this.size > this.maxSize) {
                throw new ResourceLimitExceededException("Maximum allowed stream size exceeded");
            }
        }
        return bytes;
    }
}
