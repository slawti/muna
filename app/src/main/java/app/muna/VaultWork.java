package app.muna;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class VaultWork {
    // Shared across activity recreation so an earlier commit always precedes a new open.
    private static final Executor IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Muna vault");
        thread.setDaemon(true);
        return thread;
    });
    private final Executor ui;
    private final VaultSession session;
    private volatile boolean closed;

    VaultWork(VaultSession session, Executor ui) {
        this.session = session;
        this.ui = ui;
    }

    interface Operation<T> { T run(VaultSession session) throws Exception; }

    <T> void submit(Operation<T> operation, Consumer<T> success, Runnable failure) {
        IO.execute(() -> {
            if (closed) return;
            T result;
            try {
                result = operation.run(session);
            } catch (Exception e) {
                ui.execute(() -> { if (!closed) failure.run(); });
                return;
            }
            ui.execute(() -> { if (!closed) success.accept(result); });
        });
    }

    void close() {
        closed = true;
        session.revoke();
        IO.execute(session::close);
    }
}
