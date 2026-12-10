package org.commcare.views.widgets;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaRecorder;
import android.os.Build;

import org.commcare.preferences.DeveloperPreferences;
import org.commcare.preferences.PrefValues;
import org.commcare.util.LogTypes;
import org.javarosa.core.services.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static android.media.MediaFormat.MIMETYPE_AUDIO_AAC;

public class AudioRecordingHelper {
    private static final int HEAAC_SAMPLE_RATE = 44100;
    private static final int AMRNB_SAMPLE_RATE = 8000;
    private static final int OPUS_SAMPLE_RATE = 48000;
    private static final int BALANCED_BIT_RATE = 24000;

    static final class EncoderProfile {
        final int encoder, samplerate, bitrate, container;
        public EncoderProfile(int encoder, int samplerate) {
            this(encoder, samplerate, -1);
        }
        public EncoderProfile(int encoder, int samplerate, int bitrate) {
            this(encoder, samplerate, bitrate, MediaRecorder.OutputFormat.MPEG_4);
        }
        public EncoderProfile(int encoder, int samplerate, int bitrate, int container) {
            this.encoder = encoder;
            this.samplerate = samplerate;
            this.bitrate = bitrate;
            this.container = container;
        }
    }


    public MediaRecorder setupRecorder(String fileName, String profile) {
        MediaRecorder recorder = new MediaRecorder();

        EncoderProfile encoder = filterBestSupportedEncoder(profile);

        if (PrefValues.AUDIO_QUALITY_SMALLEST.equals(profile) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            recorder.setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION);
        } else if (PrefValues.AUDIO_QUALITY_BALANCED.equals(profile)) {
            recorder.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION);
        } else {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            recorder.setPrivacySensitive(true);
        }

        recorder.setOutputFormat(encoder.container);
        recorder.setAudioEncoder(encoder.encoder);
        recorder.setAudioSamplingRate(encoder.samplerate);

        if (encoder.bitrate != -1) {
            recorder.setAudioEncodingBitRate(encoder.bitrate);
        }

        recorder.setOutputFile(fileName);

        try {
            recorder.prepare();
            Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Preparing recording: " + fileName
                    + " | " + encoder.samplerate
                    + " | " + encoder.encoder
                    + " | " + encoder.bitrate);

        } catch (IOException e) {
            recorder.release();
            throw new IllegalStateException("Could not prepare the recorder for " + fileName, e);
        }
        return recorder;
    }

    /**
     * @return the file extension matching what setupRecorder() will write for this profile
     */
    public String getFileExtension(String profile) {
        return fileExtensionFor(filterBestSupportedEncoder(profile));
    }

    static String fileExtensionFor(EncoderProfile profile) {
        switch (profile.container) {
            case MediaRecorder.OutputFormat.MPEG_4:
                return ".m4a";
            case MediaRecorder.OutputFormat.THREE_GPP:
                return ".3gp";
            case MediaRecorder.OutputFormat.OGG:
                return ".ogg";
            default:
                throw new IllegalArgumentException("No file extension for output format " + profile.container);
        }
    }

    private EncoderProfile filterBestSupportedEncoder(String profileKey) {
        Set<Integer> supported = SupportedEncoders.ENCODERS;
        for (EncoderProfile profile : preferredEncoders(profileKey)) {
            if (supported.contains(profile.encoder)) {
                return profile;
            }
        }
        throw new IllegalStateException("No supported audio codecs for recording");
    }

    static List<EncoderProfile> preferredEncoders(String profileKey) {
        List<EncoderProfile> preferences = new ArrayList<>();
        if (PrefValues.AUDIO_QUALITY_BALANCED.equals(profileKey)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                preferences.add(new EncoderProfile(MediaRecorder.AudioEncoder.OPUS,
                        OPUS_SAMPLE_RATE, BALANCED_BIT_RATE, MediaRecorder.OutputFormat.OGG));
            }
            preferences.add(new EncoderProfile(MediaRecorder.AudioEncoder.HE_AAC, HEAAC_SAMPLE_RATE, BALANCED_BIT_RATE));
            preferences.add(new EncoderProfile(MediaRecorder.AudioEncoder.AAC, HEAAC_SAMPLE_RATE, BALANCED_BIT_RATE));
        } else {
            preferences.add(new EncoderProfile(MediaRecorder.AudioEncoder.HE_AAC, HEAAC_SAMPLE_RATE));
            preferences.add(new EncoderProfile(MediaRecorder.AudioEncoder.AMR_NB, AMRNB_SAMPLE_RATE, -1,
                    MediaRecorder.OutputFormat.THREE_GPP));
        }
        return preferences;
    }

    // The device's codecs don't change at runtime, so they are scanned once, on first use
    private static final class SupportedEncoders {
        static final Set<Integer> ENCODERS = scan();

        private static Set<Integer> scan() {
            Set<Integer> encoders = new HashSet<>();
            // Always available
            encoders.add(MediaRecorder.AudioEncoder.AAC);
            encoders.add(MediaRecorder.AudioEncoder.AMR_NB);

            boolean checkOpus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
            for (MediaCodecInfo codecInfo : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (!codecInfo.isEncoder()) {
                    continue;
                }
                for (String type : codecInfo.getSupportedTypes()) {
                    if (checkOpus && type.equalsIgnoreCase(MediaFormat.MIMETYPE_AUDIO_OPUS)) {
                        encoders.add(MediaRecorder.AudioEncoder.OPUS);
                    } else if (type.equalsIgnoreCase(MIMETYPE_AUDIO_AAC) && supportsHeAac(codecInfo)) {
                        encoders.add(MediaRecorder.AudioEncoder.HE_AAC);
                    }
                }
            }
            return Collections.unmodifiableSet(encoders);
        }

        private static boolean supportsHeAac(MediaCodecInfo codecInfo) {
            for (MediaCodecInfo.CodecProfileLevel level :
                    codecInfo.getCapabilitiesForType(MIMETYPE_AUDIO_AAC).profileLevels) {
                if (level.profile == MediaCodecInfo.CodecProfileLevel.AACObjectHE
                        || level.profile == MediaCodecInfo.CodecProfileLevel.AACObjectHE_PS) {
                    return true;
                }
            }
            return false;
        }
    }
}
