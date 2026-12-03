/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.media.MediaDataSource;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Presents a raw recording to MediaPlayer as a WAV file. */
final class GboardRamblerWavSource extends MediaDataSource {
    private final RandomAccessFile audio;
    private final byte[] header;
    private final int audioLength;

    GboardRamblerWavSource(File file) throws IOException {
        audio = new RandomAccessFile(file, "r");
        audioLength = (int) audio.length();
        header = header(audioLength);
    }

    private static byte[] header(int audioLength) {
        ByteBuffer buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + audioLength);
        buffer.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        buffer.putShort((short) 1).putShort((short) 1);
        buffer.putInt(GboardRamblerRecordings.SAMPLE_RATE);
        buffer.putInt(GboardRamblerRecordings.BYTES_PER_SECOND);
        buffer.putShort((short) 2).putShort((short) 16);
        buffer.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(audioLength);
        return buffer.array();
    }

    @Override
    public long getSize() {
        return header.length + (long) audioLength;
    }

    @Override
    public int readAt(long position, byte[] buffer, int offset, int size) throws IOException {
        if (position >= getSize()) {
            return -1;
        }
        if (position < header.length) {
            int count = Math.min(size, header.length - (int) position);
            System.arraycopy(header, (int) position, buffer, offset, count);
            return count;
        }
        audio.seek(position - header.length);
        return audio.read(buffer, offset, size);
    }

    @Override
    public void close() throws IOException {
        audio.close();
    }
}
