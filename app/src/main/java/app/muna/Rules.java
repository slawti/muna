package app.muna;

final class Rules {
    static { System.loadLibrary("muna_core"); }

    // Contact count and indices, then Home (source, days) pairs. Birthdays use ~source.
    static native int[] project(byte[] records, int today, int minute);
    static native byte[] migrate(byte[] records, int today);
    static native Change edit(byte[] document, long id, byte[] draft, int today, int minute);

    static final class Change {
        final byte[] data;
        final int[] projection;
        final int index;
        final long id;

        Change(byte[] data, int[] projection, int index, long id) {
            this.data = data;
            this.projection = projection;
            this.index = index;
            this.id = id;
        }
    }
}
