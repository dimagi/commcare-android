package org.commcare.views.widgets

import android.media.MediaRecorder
import org.commcare.preferences.PrefValues
import org.commcare.views.widgets.AudioRecordingHelper.EncoderProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRecordingHelperTest {
    @Test
    fun `MPEG-4 recordings get the m4a extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.HE_AAC, 44100)
        assertEquals(".m4a", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test
    fun `3GPP recordings get the 3gpp extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.AMR_NB, 8000, -1, MediaRecorder.OutputFormat.THREE_GPP)
        assertEquals(".3gpp", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test
    fun `Ogg recordings get the ogg extension`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.OPUS, 48000, 24000, MediaRecorder.OutputFormat.OGG)
        assertEquals(".ogg", AudioRecordingHelper.fileExtensionFor(profile))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an output format without a known extension fails`() {
        val profile = EncoderProfile(MediaRecorder.AudioEncoder.VORBIS, 48000, -1, MediaRecorder.OutputFormat.WEBM)
        AudioRecordingHelper.fileExtensionFor(profile)
    }

    @Test
    fun `the AMR fallback is written in a 3GPP container`() {
        val amr =
            AudioRecordingHelper
                .preferredEncoders(PrefValues.AUDIO_QUALITY_DEFAULT)
                .single { it.encoder == MediaRecorder.AudioEncoder.AMR_NB }
        assertEquals(MediaRecorder.OutputFormat.THREE_GPP, amr.container)
    }
}
