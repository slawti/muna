package app.muna;

final class Rules {
    static { System.loadLibrary("muna_core"); }

    // A binary view: projection, then ID and six nullable texts per record.
    static native byte[] view(byte[] records, int today, int minute);
    static native byte[] migrate(byte[] records, int today);
    static native Change edit(byte[] document, long id, byte[] draft, int today, int minute);

    static final class Change {
        final byte[] data;
        final byte[] view;
        final int index;
        final long id;

        Change(byte[] data, byte[] view, int index, long id) {
            this.data = data;
            this.view = view;
            this.index = index;
            this.id = id;
        }
    }
}
