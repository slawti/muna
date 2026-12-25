package app.muna;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class Vault {
    private static final String ALIAS = "muna.vault.v1";
    private static final String AES = "AES/GCM/NoPadding";
    private static final int IV = 12;
    private final File envelope, records;
    private byte[] key, wrapped;
    private volatile boolean revoked;

    void revoke() { revoked = true; }

    Vault(File directory) {
        envelope = new File(directory, "key.v1");
        records = new File(directory, "dates.v1");
    }

    Cipher prepare() throws Exception {
        close();
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        boolean existing = envelope.exists();
        if (!existing && records.exists()) throw new IOException("Missing envelope");
        SecretKey master = (SecretKey) store.getKey(ALIAS, null);
        if (master == null) {
            if (existing) throw new IOException("Missing device key");
            KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG | KeyProperties.AUTH_DEVICE_CREDENTIAL).build());
            master = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance(AES);
        if (existing) {
            wrapped = Files.readAllBytes(envelope.toPath());
            if (wrapped.length != IV + 32 + 16) throw new IOException("Invalid envelope");
            cipher.init(Cipher.DECRYPT_MODE, master, new GCMParameterSpec(128, wrapped, 0, IV));
        } else cipher.init(Cipher.ENCRYPT_MODE, master);
        return cipher;
    }

    boolean createdOnOpen() { return key != null && wrapped == null; }

    byte[] open(Cipher authenticated) throws Exception {
        if (wrapped == null) {
            key = new byte[32];
            new SecureRandom().nextBytes(key);
            write(envelope, pack(authenticated, key), null);
        } else key = authenticated.doFinal(wrapped, IV, wrapped.length - IV);
        if (!records.exists()) return new byte[]{'[', ']'};
        if (Files.size(records.toPath()) > 20L * 1024 * 1024 + IV + 16) throw new IOException("Oversized vault");
        byte[] blob = Files.readAllBytes(records.toPath());
        if (blob.length < IV + 16) throw new IOException("Invalid vault");
        Cipher cipher = Cipher.getInstance(AES);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, blob, 0, IV));
        return cipher.doFinal(blob, IV, blob.length - IV);
    }

    void save(byte[] plaintext) throws Exception {
        save(plaintext, null);
    }

    void save(byte[] plaintext, long[] timing) throws Exception {
        Cipher cipher = Cipher.getInstance(AES);
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        write(records, pack(cipher, plaintext), timing);
    }

    private static byte[] pack(Cipher cipher, byte[] data) throws Exception {
        byte[] iv = cipher.getIV();
        if (iv.length != IV) throw new IOException("Invalid IV");
        byte[] ciphertext = cipher.doFinal(data);
        byte[] blob = Arrays.copyOf(iv, IV + ciphertext.length);
        System.arraycopy(ciphertext, 0, blob, IV, ciphertext.length);
        return blob;
    }

    private void write(File target, byte[] blob, long[] timing) throws IOException {
        if (timing != null) timing[5] = System.nanoTime();
        File stage = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream stream = new FileOutputStream(stage)) {
            stream.write(blob);
            if (timing != null) timing[6] = System.nanoTime();
            stream.getFD().sync();
        }
        if (timing != null) timing[7] = System.nanoTime();
        if (!matches(stage, blob)) {
            throw new IOException("Staged ciphertext mismatch");
        }
        // After this check the commit may finish. The next unlock waits behind it.
        if (timing != null) timing[8] = System.nanoTime();
        if (revoked) throw new IOException("Session locked");
        Files.move(stage.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (timing != null) timing[9] = System.nanoTime();
    }

    static boolean matches(File stage, byte[] expected) throws IOException {
        if (Files.size(stage.toPath()) != expected.length) return false;
        byte[] buffer = new byte[Math.min(expected.length, 64 * 1024)];
        byte[] block = expected.length == buffer.length ? expected : new byte[buffer.length];
        try (FileInputStream input = new FileInputStream(stage)) {
            for (int offset = 0; offset < expected.length;) {
                int n = input.read(buffer, 0, Math.min(buffer.length, expected.length - offset));
                if (n <= 0) return false;
                if (n == buffer.length) {
                    if (block != expected) System.arraycopy(expected, offset, block, 0, n);
                    if (!Arrays.equals(block, buffer)) return false;
                } else {
                    for (int i = 0; i < n; i++) if (buffer[i] != expected[offset + i]) return false;
                }
                offset += n;
            }
            return input.read() == -1;
        }
    }

    void close() {
        if (key != null) Arrays.fill(key, (byte) 0);
        key = null;
        wrapped = null;
    }
}
