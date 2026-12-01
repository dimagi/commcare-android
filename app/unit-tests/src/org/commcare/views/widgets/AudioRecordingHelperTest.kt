package org.commcare.views.widgets

import android.media.MediaRecorder
import org.commcare.views.widgets.AudioRecordingHelper.EncoderProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRecordingHelperTest {
    @Test
    fun `AAC recordings in MPEG-4 get the m4a extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.HE_AAC, 44100)
        assertEquals(".m4a", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test
    fun `AMR recordings in MPEG-4 get the 3GPP audio extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.AMR_NB, 8000)
        assertEquals(".3gp", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test
    fun `Ogg recordings get the ogg extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.OPUS, 48000, 24000, MediaRecorder.OutputFormat.OGG)
        assertEquals(".ogg", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an output format without a known extension fails`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.AMR_NB, 8000, -1, MediaRecorder.OutputFormat.THREE_GPP)
        AudioRecordingHelper.fileExtensionFor(profile)
    }
}
