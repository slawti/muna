package app.muna;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;

final class Fixtures {
    static byte[] document(int count) throws Exception {
        if (count != 100 && count != 1_000 && count != 10_000) {
            throw new IllegalArgumentException("Unsupported benchmark record count");
        }
        LocalDate upcoming = LocalDate.of(2099, 1, 1);
        LocalDate past = LocalDate.of(1999, 1, 1);
        String longNotes = String.join("", Collections.nCopies(256, "Synthetic note. "));
        StringBuilder legacy = new StringBuilder("[{\"title\":\"Benchmark event\",\"date\":\"")
                .append(upcoming).append("\"}");
        for (int i = 1; i < count; i++) {
            legacy.append(',');
            switch (i % 4) {
                case 0:
                    legacy.append("{\"title\":\"Synthetic event\",\"date\":\"")
                            .append(upcoming.plusDays(1 + i % 365)).append("\"}");
                    break;
                case 1:
                    legacy.append("{\"name\":\"Synthetic contact\",\"birthday\":\"2000-02-29\"}");
                    break;
                case 2:
                    legacy.append("{\"title\":\"Synthetic event\",\"date\":\"")
                            .append(past.plusDays(i % 365)).append("\"}");
                    break;
                case 3:
                    legacy.append("{\"name\":\"Synthetic contact\",\"notes\":\"")
                            .append(i % 16 == 3 ? longNotes : "").append("\"}");
                    break;
            }
        }
        byte[] data = Rules.migrate(legacy.append(']').toString().getBytes(StandardCharsets.UTF_8), 0);
        if (data == null) throw new IOException("Invalid benchmark fixture");
        return data;
    }
}
