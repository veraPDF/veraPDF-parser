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
package org.verapdf.io;

import org.verapdf.as.filters.io.ASBufferedInFilter;
import org.verapdf.as.io.ASInputStream;
import org.verapdf.as.io.ASMemoryInStream;
import org.verapdf.exceptions.ResourceLimitExceededException;
import org.verapdf.parser.BaseParserInputStream;

import java.io.IOException;
import java.io.InputStream;

/**
 * Represents stream in which seek for a particular byte offset can be performed.
 * On creation, contents of this stream should be written into file or memory
 * buffer.
 *
 * @author Sergey Shemyakov
 */
public abstract class SeekableInputStream extends ASInputStream implements BaseParserInputStream {

    private static final int MAX_BUFFER_SIZE = 10240;

    /**
     * Optional hard cap, in bytes, on the size of a single stream that is spilled to a temporary file
     * ({@code null} means no cap). It guards against a small input whose decoded content expands without
     * bound (a "decompression bomb"): a stream that exceeds the cap is rejected with a
     * {@link org.verapdf.exceptions.ResourceLimitExceededException} instead of being written out in full. The
     * limit is wired into {@link #getSeekableStream(InputStream)}, which is the path taken by decoded
     * object streams and other non-seekable input. Default {@code null}, so behaviour is unchanged.
     */
    private static volatile Integer maxStreamSize = null;

    /**
     * Configurable in-memory buffer threshold: input up to this size is kept in memory, larger
     * input is spilled to a temporary file. Defaults to {@link #MAX_BUFFER_SIZE}. A larger value
     * trades memory for fewer temporary files; a smaller value does the opposite.
     */
    private static volatile int maxBufferSize = MAX_BUFFER_SIZE;

    /**
     * Sets the hard cap in bytes for a single spilled stream. A non-positive value removes the cap.
     *
     * @param bytes maximum stream size in bytes, or a non-positive value to remove the cap
     */
    public static void setMaxStreamSize(int bytes) {
        maxStreamSize = bytes > 0 ? bytes : null;
    }

    /**
     * @return the current spilled-stream cap in bytes, or {@code null} if no cap is set
     */
    public static Integer getMaxStreamSize() {
        return maxStreamSize;
    }

    /**
     * Sets the in-memory buffer threshold in bytes. Values below 1 restore the default.
     *
     * @param bytes buffer threshold in bytes, or a non-positive value for the default
     */
    public static void setMaxBufferSize(int bytes) {
        maxBufferSize = bytes > 0 ? bytes : MAX_BUFFER_SIZE;
    }

    /**
     * @return the current in-memory buffer threshold in bytes
     */
    public static int getMaxBufferSize() {
        return maxBufferSize;
    }

    /**
     * Goes to a particular byte in stream.
     *
     * @param offset is offset of a byte to go to.
     * @throws IOException if the offset lies behind the data, whether these are kept in memory or in a file.
     */
    public abstract void seek(long offset) throws IOException;

    /**
     * Gets offset of current byte.
     *
     * @return offset of byte to be read next.
     */
    public abstract long getOffset() throws IOException;

    public abstract long getCurrentOffset();

    /**
     * Gets total length of stream.
     *
     * @return length of stream in bytes.
     */
    public abstract long getStreamLength() throws IOException;

    /**
     * Gets next byte without reading it.
     *
     * @return next byte.
     */
    @Override
    public abstract int peek() throws IOException;

    /**
     * Gets substream of this stream that starts at given offset and has given
     * length.
     *
     * @param startOffset is starting offset of substream.
     * @param length      is length of substream.
     */
    public abstract ASInputStream getStream(long startOffset, long length) throws IOException;

    public abstract SeekableInputStream getSeekableStream(long startOffset, long length) throws IOException;

    /**
     * {@inheritDoc}
     */
    @Override
    public void incrementResourceUsers() {
        this.resourceUsers.increment();
    }

    @Override
    public void decrementResourceUsers() {
        this.resourceUsers.decrement();
    }

    /**
     * @return true if end of stream is reached.
     */
    @Override
    public boolean isEOF() throws IOException {
        return this.getOffset() == this.getStreamLength();
    }

    /**
     * Resets reading pointer one byte backwards.
     */
    @Override
    public void unread() throws IOException {
        this.seek(this.getOffset() - 1);
    }

    /**
     * Resets reading pointer several bytes backwards.
     *
     * @param count is number of bytes to unread.
     */
    @Override
    public void unread(final int count) throws IOException {
        this.seek(this.getOffset() - count);
    }

    /**
     * Sets reading pointer several bytes forward.
     *
     * @param pos is amount of bytes to skip.
     */
    public void seekFromCurrentPosition(final long pos) throws IOException {
        this.seek(getOffset() + pos);
    }

    /**
     * Seeks given number of bytes from the end of stream.
     *
     * @param pos is a number of bytes to seek from the end of stream.
     */
    public void seekFromEnd(final long pos) throws IOException {
        final long size = this.getStreamLength();
        this.seek(size - pos);
    }

    /**
     * Reads next byte from stream.
     *
     * @return the byte read.
     */
    @Override
    public byte readByte() throws IOException {
        int next = this.read();
        if (next < 0) {
            throw new IOException("End of file is reached");
        }
        return (byte) next;
    }

    /**
     * Returns InternalInputStream or ASMemoryInStream constructed from given
     * stream depending on stream length.
     *
     * @param stream is stream to turn into seekable stream.
     * @return SeekableStream that contains data of passed stream.
     */
    public static SeekableInputStream getSeekableStream(InputStream stream) throws IOException {
        if (stream instanceof SeekableInputStream) {
            SeekableInputStream seekableStream = (SeekableInputStream) stream;
            long offset = seekableStream.getOffset();
            long remaining = seekableStream.getStreamLength() - offset;
            SeekableInputStream result = seekableStream.getSeekableStream(offset, remaining);
            seekableStream.seekFromEnd(0);
            return result;
        }
        return getSeekableStream(stream, maxStreamSize);
    }

    public static SeekableInputStream getSeekableStream(InputStream stream, Integer maxStreamSize) throws IOException {
        int totalRead = 0;
        byte[] buffer = new byte[0];
        byte[] temp = new byte[ASBufferedInFilter.BF_BUFFER_SIZE];
        int bufferThreshold = maxBufferSize;
        int maximumSize = maxStreamSize == null ? bufferThreshold : Math.min(bufferThreshold, maxStreamSize + 1);
        while (totalRead < maximumSize) {
            int read = stream.read(temp);
            if (read == -1) {
                return new ASMemoryInStream(buffer, buffer.length, false);
            }
            buffer = ASBufferedInFilter.concatenate(buffer, buffer.length, temp, read);
            totalRead += read;
        }
        if (maxStreamSize != null && totalRead > maxStreamSize) {
            throw new ResourceLimitExceededException("Maximum allowed stream size exceeded");
        }
        return InternalInputStream.createConcatenated(buffer, stream, maxStreamSize);
    }

}
