package app.muna;

import java.util.Arrays;
import java.util.concurrent.*;

// Host JNI test using benchmark fixtures, which are absent from the debug APK.
public final class SearchTest {
    public static void main(String[] args) throws Exception {
        for (int count : new int[]{100, 1_000, 10_000}) {
            byte[] doc = Fixtures.document(count);
            Records records = Records.decode(Rules.view(doc, 20000, 0));
            if (records == null || records.rows.length != count) throw new AssertionError("Decode");
            if (records.ids[0] != 1 || records.ids[count - 1] != count) throw new AssertionError("IDs");
            rapidInput(records);
            Search shared = records.search("birthday");
            assert shared == records.search("birthday");
            assert shared != records.search("anniversaire");
            assert records.search("anniversaire").filter(records.projection, true, "anniversaire")[0] == count / 4;
            Rules.Change edit = Rules.edit(doc, 2, "{\"name\":\"Renamed\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8), 20000, 0);
            Records changed = records.apply(edit, 2, false);
            assert changed.search("birthday").filter(changed.projection, true, "renamed")[0] == 1;
            assert shared.filter(records.projection, true, "renamed")[0] == 0;
            Search search = new Search(records, "%1$s’s birthday");
            int[] projection = records.projection;
            for (String query : new String[]{"s", "synthetic"}) {
                int[] home = search.filter(projection, false, query);
                if (home.length != 1 + 2 * (3 * count / 4 - 1)) throw new AssertionError("Home count");
                int next = 1;
                for (int i = 1 + projection[0]; i < projection.length; i += 2) {
                    if (projection[i] == 0) continue;
                    if (home[next++] != projection[i] || home[next++] != projection[i+1]) throw new AssertionError("Home order");
                }
                if (!Arrays.equals(search.filter(projection, true, query), Arrays.copyOf(projection, 1 + count / 2))) {
                    throw new AssertionError("Contact order");
                }
            }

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
        System.out.println("SearchTest passed at 100, 1000 and 10000 records");
    }

    private static void rapidInput(Records records) throws Exception {
        BlockingQueue<Runnable> ui = new LinkedBlockingQueue<>();
        VaultWork work = new VaultWork(new VaultSession(new java.io.File(".")), ui::add);
        Search.Requests search = new Search.Requests(work, "birthday");
        Runnable fail = () -> { throw new AssertionError("Unexpected search failure"); };
        int[][] shown = {null};
        try {
            for (String query : new String[]{"b", "bi", "birth", "birthday"}) {
                search.run(records, false, query, result -> {
                    if (!query.equals("birthday")) throw new AssertionError("Stale result");
                    shown[0] = result;
                }, fail);
            }
            if (shown[0] != null) throw new AssertionError("Synchronous filtering");
            drain(work, ui);
            if (shown[0].length != 1 + records.rows.length / 2) throw new AssertionError("Birthday count");
            Search first = records.search("birthday");
            Search.Requests contacts = new Search.Requests(work, "birthday");
            contacts.run(records, true, "birthday", result -> shown[0] = result, fail);
            drain(work, ui);
            assert shown[0][0] == records.rows.length / 4 && first == records.search("birthday");
            search.run(records, false, "absent", result -> shown[0] = result, fail);
            search.run(records, false, "", result -> shown[0] = result, fail);
            if (shown[0] != records.projection) throw new AssertionError("Clear must be immediate");
            drain(work, ui);
            if (shown[0] != records.projection) throw new AssertionError("Late result after clear");
        } finally { work.close(); }
    }

    private static void drain(VaultWork work, BlockingQueue<Runnable> ui) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        work.submit(session -> true, ignored -> done.countDown(), done::countDown);
        while (done.getCount() > 0) {
            Runnable callback = ui.poll(5, TimeUnit.SECONDS);
            if (callback == null) throw new AssertionError("Search timed out");
            callback.run();
        }
    }
}
