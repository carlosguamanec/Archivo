package dev.archivo.plus;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SessionStore {
    private static final String KEY_ALIAS = "archivo-chatgpt-session-v1";
    private final AtomicFile file;
    private final Context context;

    SessionStore(Context context) {
        this.context = context.getApplicationContext();
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), "chatgpt-session"));
    }

    String hostId() throws IOException {
        var settings = context.getSharedPreferences("installation", Context.MODE_PRIVATE);
        String host = settings.getString("host", null);
        if (host != null) return host;
        host = "urn:uuid:" + UUID.randomUUID();
        if (!settings.edit().putString("host", host).commit()) {
            throw new IOException("Unable to persist installation ID.");
        }
        return host;
    }

    JSONObject load() throws Exception {
        byte[] encrypted;
        try {
            encrypted = file.readFully();
        } catch (FileNotFoundException missing) {
            if (!file.getBaseFile().exists()) return new JSONObject();
            throw missing;
        }
        if (encrypted.length < 28) throw new IOException("Stored session is unreadable.");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, encrypted, 0, 12));
        return new JSONObject(new String(cipher.doFinal(encrypted, 12, encrypted.length - 12), StandardCharsets.UTF_8));
    }

    void save(JSONObject value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IOException("Unexpected Keystore IV length.");
        byte[] ciphertext = cipher.doFinal(value.toString().getBytes(StandardCharsets.UTF_8));
        byte[] combined = Arrays.copyOf(iv, iv.length + ciphertext.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);

        FileOutputStream output = file.startWrite();
        try {
            output.write(combined);
            file.finishWrite(output);
        } catch (IOException | RuntimeException error) {
            file.failWrite(output);
            throw error;
        }
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
