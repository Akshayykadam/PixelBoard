/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;

import java.io.File;

/** Turns a saved Rambler recording into text. */
public interface GboardRamblerTranscriber {
    /**
     * Blocks until the whole recording is transcribed.
     *
     * @param pcm raw 16 kHz mono 16-bit audio
     */
    String transcribe(Context context, File pcm) throws Exception;
}
