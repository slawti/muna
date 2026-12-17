package app.muna;

final class Backup {
    static { System.loadLibrary("muna_core"); }

    // Null on any invalid input, wrong password or corruption. Never throws.
    static native byte[] seal(byte[] document, byte[] password);
    static native byte[] open(byte[] file, byte[] password);
}