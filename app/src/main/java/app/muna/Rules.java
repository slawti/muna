package app.muna;

final class Rules {
    static { System.loadLibrary("muna_core"); }

    // A binary view: projection, then ID and six nullable texts per record.
    static native byte[] view(byte[] records, int today, int minute);
    static native byte[] migrate(byte[] records, int today);
    static Change edit(byte[] document, long id, byte[] draft, int today, int minute) {
        return editTimed(document, id, draft, today, minute, null);
    }
    static native Change editTimed(byte[] document, long id, byte[] draft, int today, int minute, long[] timing);

    static final class Change {
        final byte[] data;
        // Full projection followed by one added/replaced row, or zero rows for deletion.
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
