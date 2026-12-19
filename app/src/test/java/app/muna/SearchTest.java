package app.muna;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class SearchTest {
    public static void main(String[] args) throws Exception {
        for (int count : new int[]{100, 10_000}) {
            byte[] doc = Fixtures.document(count);
            Records records = Records.decode(Rules.view(doc, 20000, 0));
            if (records == null || records.rows.length != count) throw new AssertionError("Decode");
            if (records.ids[0] != 1 || records.ids[count - 1] != count) throw new AssertionError("IDs");
            Search search = new Search(records, "%1$s’s birthday");
            int[] projection = records.projection;

            if (!Arrays.equals(search.filter(projection, true, "  "), projection)) throw new AssertionError("Blank");
            if (search.filter(projection, true, "absent").length != 1) throw new AssertionError("No match");
            // Fixtures use "Synthetic contact" names and "Benchmark event" titles.
            if (search.filter(projection, true, "synthetic contact")[0] <= 0) throw new AssertionError("Contact match");
            if (search.filter(projection, false, "benchmark")[1] < 0) throw new AssertionError("Home match");
            // The word the row displays for a birthday contact must match.
            if (search.filter(projection, true, "birthday")[0] <= 0) throw new AssertionError("Label match");
            // A note only present on some contacts must not match everything.
            if (search.filter(projection, true, "synthetic note")[0] >= search.filter(projection, true, "contact")[0]) {
                throw new AssertionError("Notes overmatch");
            }
        }
        System.out.println("SearchTest passed at 100 and 10000 records");
    }
}
