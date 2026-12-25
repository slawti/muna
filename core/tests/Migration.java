package app.muna;

import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

// Host-only: use an ephemeral wrapping key in place of Android Keystore.
final class Migration {
    static final String AES = "AES/GCM/NoPadding";
    static Path dir, file, stage;
    static SecretKey master;

    static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static VaultSession reopen() throws Exception {
        VaultSession session = new VaultSession(dir.toFile());
        Vault vault = (Vault) field(VaultSession.class, "vault").get(session);
        byte[] wrapped = Files.readAllBytes(dir.resolve("key.v1"));
        field(Vault.class, "wrapped").set(vault, wrapped);
        Cipher cipher = Cipher.getInstance(AES);
        cipher.init(Cipher.DECRYPT_MODE, master, new GCMParameterSpec(128, wrapped, 0, 12));
        session.open(cipher);
        assert !new VaultSession.Snapshot(session).newVault;
        return session;
    }

    interface Attempt { void run() throws Exception; }
    static void mustFail(Attempt attempt) throws Exception {
        byte[] before = Files.readAllBytes(file);
        try { attempt.run(); throw new AssertionError("Unexpected success"); }
        catch (java.io.IOException | javax.crypto.AEADBadTagException expected) {
            if (!Arrays.equals(before, Files.readAllBytes(file))) throw new AssertionError("Overwrite");
        }
    }

    static void backgroundWrites() throws Exception {
        BlockingQueue<Runnable> ui = new LinkedBlockingQueue<>();
        VaultSession active = reopen();
        VaultWork work = new VaultWork(active, ui::add);
        Runnable unexpected = () -> { throw new AssertionError("Unexpected callback"); };
        Thread caller = Thread.currentThread();
        for (String label : new String[]{"First", "Second"}) {
            work.submit(session -> {
                assert Thread.currentThread() != caller;
                session.update(-1, new JSONObject().put("name", label));
                return new VaultSession.Snapshot(session);
            }, result -> { throw new AssertionError("Stale success"); }, unexpected);
        }
        // Hold callbacks until a later session is active. Pause a third save before staging.
        CountDownLatch started = new CountDownLatch(1), resume = new CountDownLatch(1);
        work.submit(session -> {
            started.countDown();
            if (!resume.await(5, TimeUnit.SECONDS)) throw new AssertionError();
            session.update(2, null);
            return true;
        }, result -> unexpected.run(), unexpected);
        assert started.await(5, TimeUnit.SECONDS);
        assert ui.size() == 2;
        work.submit(session -> { throw new AssertionError("Queued work ran"); }, value -> unexpected.run(), unexpected);
        work.close();
        resume.countDown();
        CompletableFuture<VaultSession> opened = new CompletableFuture<>();
        VaultWork next = new VaultWork(new VaultSession(dir.toFile()), Runnable::run);
        next.submit(session -> reopen(), opened::complete, () -> opened.completeExceptionally(new AssertionError()));
        VaultSession fresh = opened.get(5, TimeUnit.SECONDS);
        assert !active.isOpen();
        assert fresh.records().rows.length == 4;
        assert fresh.records().rows[0].id == 2;
        assert fresh.records().rows[2].get(Records.NAME).equals("First");
        assert fresh.records().rows[3].get(Records.NAME).equals("Second");
        ui.forEach(Runnable::run);
        fresh.close();
        next.close();
        Files.deleteIfExists(stage);
    }

    static void stagedComparison() throws Exception {
        byte[] expected = new byte[256 * 1024 + 17];
        new java.util.Random(42).nextBytes(expected);
        Files.write(stage, expected);
        assert Vault.matches(stage.toFile(), expected);
        for (int index : new int[]{0, 65535, 65536, expected.length - 1}) {
            expected[index] ^= 1;
            assert !Vault.matches(stage.toFile(), expected);
            expected[index] ^= 1;
        }
        assert !Vault.matches(stage.toFile(), Arrays.copyOf(expected, expected.length - 1));
        assert !Vault.matches(stage.toFile(), Arrays.copyOf(expected, expected.length + 1));
        Files.delete(stage);
    }

    public static void main(String[] args) throws Exception {
        if (!Migration.class.desiredAssertionStatus()) throw new AssertionError("Use -ea");
        dir = Files.createTempDirectory("muna-synthetic-");
        file = dir.resolve("dates.v1");
        stage = dir.resolve("dates.v1.tmp");
        stagedComparison();
        master = KeyGenerator.getInstance("AES").generateKey();
        Cipher wrap = Cipher.getInstance(AES);
        wrap.init(Cipher.ENCRYPT_MODE, master);
        VaultSession fresh = new VaultSession(dir.toFile());
        fresh.open(wrap);
        assert new VaultSession.Snapshot(fresh).newVault;
        VaultSession empty = reopen();
        assert empty.records().rows.length == 0;
        empty.close();
        Vault seed = (Vault) field(VaultSession.class, "vault").get(fresh);
        seed.save("{\"version\":99,\"records\":[]}".getBytes());
        mustFail(Migration::reopen);
        String contact = "{\"name\":\"Twin\",\"birthday\":\"2000-02-29\",\"notes\":\"test\"}";
        seed.save(("[" + contact + "," + contact + "]").getBytes());
        fresh.close();
        Files.createDirectory(stage); // Simulate staging failure before replacement.
        mustFail(Migration::reopen);
        Files.delete(stage);
        Files.write(stage, new byte[]{1}); // Interrupted, uncommitted stage.
        VaultSession s = reopen();
        assert s.records().rows.length == 2 && s.records().projection.length == 7;
        s.close();
        byte[] migrated = Files.readAllBytes(file);
        s = reopen();
        assert Arrays.equals(migrated, Files.readAllBytes(file));
        s.update(1, null); // Second contact shifts to position zero.
        s.update(2, new JSONObject(contact).put("name", "Edited"));
        s.update(-1, new JSONObject(contact));
        s.close();
        VaultSession saved = reopen();
        assert saved.records().rows[0].id == 2;
        assert saved.records().rows[0].get(Records.NAME).equals("Edited");
        assert saved.records().rows[1].id == 3;
        mustFail(() -> saved.update(1, null));
        Files.createDirectory(stage);
        mustFail(() -> saved.update(2, null));
        JSONObject retry = new JSONObject(contact).put("name", "Retry");
        mustFail(() -> saved.update(3, retry));
        assert saved.records().rows.length == 2;
        Files.delete(stage);
        long[] timing = new long[10];
        saved.update(3, retry, timing);
        assert timing[0] > 0 && timing[3] - timing[2] >= timing[0];
        for (int i = 2; i < timing.length; i++) assert timing[i] >= timing[i-1];
        saved.close();
        VaultSession verified = reopen();
        assert verified.records().rows[1].get(Records.NAME).equals("Retry");
        assert verified.records().rows[1].id == 3;
        JSONObject date = new JSONObject().put("title", "Test").put("date", "2026-12-17");
        verified.update(-1, date);
        verified.update(4, date.put("time", "09:00").put("notes", "private"));
        mustFail(() -> verified.update(4, new JSONObject(date.toString()).put("time", "25:60")));
        verified.close();
        VaultSession timed = reopen();
        assert timed.records().rows.length == 3;
        assert timed.records().rows[2].get(Records.TIME).equals("09:00");
        assert timed.records().rows[2].get(Records.NOTES).equals("private");
        timed.update(4, null);
        timed.close();
        backgroundWrites();
        VaultSession restored = reopen();
        byte[] intact = Files.readAllBytes(file);
        byte[] backupDoc = "{\"version\":2,\"nextId\":9,\"records\":[{\"id\":7,\"title\":\"Restored\",\"date\":\"2027-01-01\"}]}".getBytes();
        mustFail(() -> restored.restore("{\"version\":2,\"nextId\":1,\"records\":[{\"title\":\"bad\"}]}".getBytes()));
        assert Arrays.equals(intact, Files.readAllBytes(file));
        Files.createDirectory(stage);
        mustFail(() -> restored.restore(backupDoc));
        assert Arrays.equals(intact, Files.readAllBytes(file));
        Files.delete(stage);
        restored.restore(backupDoc);
        assert restored.records().rows.length == 1;
        restored.close();
        VaultSession afterRestore = reopen();
        assert afterRestore.records().rows.length == 1;
        assert afterRestore.records().rows[0].get(Records.TITLE).equals("Restored");
        assert afterRestore.records().rows[0].id == 7;
        afterRestore.restore("{\"version\":2,\"nextId\":1,\"records\":[]}".getBytes());
        assert afterRestore.records().rows.length == 0;
        afterRestore.close();
        VaultSession cleared = reopen();
        assert cleared.records().rows.length == 0;
        cleared.close();
        VaultSession sealed = reopen();
        byte[] doc = sealed.documentCopy();
        byte[] pw = "correct horse".getBytes();
        byte[] backupFile = Backup.seal(doc, pw);
        assert backupFile != null;
        byte[] opened = Backup.open(backupFile, pw);
        assert Arrays.equals(doc, opened);
        assert Backup.open(backupFile, "wrong password".getBytes()) == null;
        backupFile[50] ^= 1;
        assert Backup.open(backupFile, pw) == null;
        Arrays.fill(doc, (byte)0);
        Arrays.fill(pw, (byte)0);
        Arrays.fill(opened, (byte)0);
        sealed.close();
        byte[] damaged = Files.readAllBytes(file);
        damaged[damaged.length - 1] ^= 1;
        Files.write(file, damaged);
        mustFail(Migration::reopen);
        Files.delete(file);
        Files.delete(dir.resolve("key.v1"));
        Files.delete(dir);
        System.out.println("Encrypted migration checks passed");
    }
}
