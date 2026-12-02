package org.commcare.network;

import org.commcare.models.encryption.EncryptedFileDiagnostics;
import org.commcare.utils.FormUploadUtil;
import org.javarosa.core.io.StreamsUtil;
import org.javarosa.core.io.StreamsUtil.InputIOException;
import org.javarosa.core.io.StreamsUtil.OutputIOException;
import org.javarosa.core.services.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.Key;

import javax.annotation.Nullable;
import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * @author ctsims
 */
public class EncryptedFileBody extends RequestBody {
    private static final byte[] JPEG_SIGNATURE = {(byte)0xFF, (byte)0xD8, (byte)0xFF};
    // MP4/3GP/M4A files carry "ftyp" at bytes 4-7
    private static final byte[] MP4_FTYP = {'f', 't', 'y', 'p'};

    private final File file;
    private final Key key;
    private final String transformation;
    private final boolean isKeyFromAndroidKeyStore;
    private final MediaType contentType;

    public EncryptedFileBody(
            MediaType contentType,
            File file,
            Key key,
            String transformation,
            boolean isKeyFromAndroidKeyStore
    ) {
        this.contentType = contentType;
        this.file = file;
        this.key = key;
        this.transformation = transformation;
        this.isKeyFromAndroidKeyStore = isKeyFromAndroidKeyStore;
    }

    @Override
    public long contentLength() {
        return -1;
    }

    @Override
    public void writeTo(BufferedSink sink) throws IOException {
        FileInputStream fis = new FileInputStream(file);
        byte[] iv = null;
        if (isKeyFromAndroidKeyStore) {
            int ivLength = fis.read() & 0xFF;
            iv = new byte[ivLength];
            fis.read(iv, 0, ivLength);
        }

        //The only time this can cause issues is if the body has disappeared since construction. Don't worry about that, since
        //it'll get caught when we initialize.
        Cipher cipher;
        if (!isKeyFromAndroidKeyStore) {
            cipher = FormUploadUtil.getDecryptCipher(key);
        } else {
            cipher = FormUploadUtil.getDecryptCipher(key, transformation, iv);
        }
        try (CipherInputStream cis = new CipherInputStream(fis, cipher)) {
            StreamsUtil.writeFromInputToOutputUnmanaged(cis, sink.outputStream());
        } catch (InputIOException iioe) {
            // This is to investigate an issue causing 'pad block corrupted' errors when decrypting files.
            Throwable cause = iioe.getWrapped() != null ? iioe.getWrapped().getCause() : null;
            if (cause instanceof BadPaddingException) {
                Logger.exception(
                        "Bad padding exception when decrypting file: " + file.getName() + " length=" + file.length()
                                + " firstBlock=" + describeFirstBlock(),
                        iioe.getWrapped()
                );
            }
            //Here we want to retain the fundamental problem of the _input_ being responsible for the issue
            //so we can differentiate between bad reads and bad network
            throw iioe;
        } catch (OutputIOException oe) {
            //We want the original exception here.
            throw oe.getWrapped();
        }
    }

    /**
     * Tells a wrong key apart from a damaged file: if the first block still decrypts to a known
     * file signature (JPEG, or the MP4 family used for audio and video), the key is right and
     * only the end of the file is damaged.
     */
    private String describeFirstBlock() {
        if (isKeyFromAndroidKeyStore) {
            return "not-checked";
        }
        try {
            byte[] plain = EncryptedFileDiagnostics.decryptFirstBlock(file, key);
            if (plain == null) {
                return "short-file";
            }
            if (matchesAt(plain, 0, JPEG_SIGNATURE)) {
                return "jpeg";
            }
            if (matchesAt(plain, 4, MP4_FTYP)) {
                return "mp4";
            }
            return "unrecognized";
        } catch (Exception e) {
            return "check-failed:" + e.getClass().getSimpleName();
        }
    }

    private static boolean matchesAt(byte[] data, int offset, byte[] signature) {
        for (int i = 0; i < signature.length; i++) {
            if (data[offset + i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    @Override
    public MediaType contentType() {
        return contentType;
    }

}
