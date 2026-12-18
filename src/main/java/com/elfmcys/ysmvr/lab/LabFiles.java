package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static com.elfmcys.ysmvr.lab.Motion.Clip;

/** File work never blocks the game render thread. Completions are consumed on the UI thread. */
final class LabFiles {
    final Path folder;
    private CompletableFuture<Runnable> job;
    private final Consumer<String> notify;
    LabFiles(Path dir, Consumer<String> notify) {
        folder = dir;
        this.notify = notify;
    }
    boolean busy() { return job != null; }
    void update() {
        if (job == null || !job.isDone()) return;
        var done = job;
        job = null;
        done.join().run();
    }
    interface Read<T> { T get() throws IOException; }
    private <T> void submit(String message, Read<T> work, Consumer<T> apply) {
        if (busy()) return;
        notify.accept(message);
        job = CompletableFuture.supplyAsync(() -> {
            try {
                T value = work.get();
                return () -> apply.accept(value);
            } catch (IOException | RuntimeException e) {
                return () -> notify.accept(tr("ysmvr.file.file_error") + e.getMessage());
            }
        });
    }
    void save(Clip clip, Runnable saved) {
        submit(tr("ysmvr.file.saving_motion"), () -> Recording.save(folder,clip),
                path -> {
                    saved.run();
                    notify.accept(tr("ysmvr.file.saved") + path.getFileName());
                });
    }
    void list(Consumer<List<Path>> apply) {
        submit(tr("ysmvr.file.reading_replay_folder"), () -> Recording.list(folder), apply);
    }
    void load(Path path, Consumer<Clip> apply) {
        submit(tr("ysmvr.file.loading_replay"), () -> Recording.read(path), apply);
    }
}
