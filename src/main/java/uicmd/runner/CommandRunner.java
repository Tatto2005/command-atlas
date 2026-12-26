package uicmd.runner;

import uicmd.platform.PlatformSupport;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.io.IOException;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** A cancellable run. Cancellation is retained even before process startup completes. */
public final class CommandRunner {
    private static final Logger LOG = Logger.getLogger(CommandRunner.class.getName());
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicBoolean timedOut = new AtomicBoolean();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "uicmd-timeouts");
        thread.setDaemon(true);
        return thread;
    });
    private Process process;

    /** A single writer keeps lines ordered without blocking the JavaFX thread on a full pipe. */
    public static final class Input {
        private final BlockingQueue<String> pending = new ArrayBlockingQueue<>(32);
        private final Consumer<String> error;
        private boolean ended;
        private Thread writer;

        public Input(Consumer<String> error) { this.error = error; }

        public synchronized boolean send(String text) {
            return !ended && pending.offer(text + System.lineSeparator());
        }
        public synchronized boolean end() {
            if (ended || !pending.offer("")) return false;
            ended = true;
            return true;
        }
        private synchronized void start(Process process, Charset charset) {
            writer = Thread.ofVirtual().start(() -> {
                try (var stream = new OutputStreamWriter(process.getOutputStream(), charset)) {
                    while (true) {
                        String line = pending.take();
                        if (line.isEmpty()) break;
                        stream.write(line);
                        stream.flush();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (IOException ex) {
                    if (process.isAlive()) error.accept("The program stopped accepting input.");
                } finally { finish(); }
            });
        }
        private synchronized void finish() {
            ended = true;
            pending.clear();
            if (writer != null && writer != Thread.currentThread()) writer.interrupt();
            writer = null;
        }
    }

    public void cancel() {
        cancelled.set(true);
        synchronized (this) {
            if (process != null && process.isAlive()) PlatformSupport.terminate(process);
        }
    }
    public boolean cancelled() { return cancelled.get(); }
    public boolean timedOut() { return timedOut.get(); }

    public void run(List<String> command, Charset charset, Consumer<String> output, BiConsumer<Integer, String> finished) {
        run(command, RunSettings.defaults(), charset, output, finished);
    }
    public void run(List<String> command, RunSettings settings, Charset charset, Consumer<String> output, BiConsumer<Integer, String> finished) {
        run(command, settings, charset, null, output, finished);
    }
    public void run(List<String> command, RunSettings settings, Charset charset, Input input,
                    Consumer<String> output, BiConsumer<Integer, String> finished) {
        Thread worker = new Thread(() -> {
            int code = -1;
            String error = null;
            ScheduledFuture<?> timeout = null;
            try {
                if (cancelled.get()) return;
                ProcessBuilder builder = new ProcessBuilder(PlatformSupport.guardianCommand(command));
                if (!settings.directory().isBlank()) builder.directory(new File(settings.directory()));
                builder.environment().putAll(settings.environment());
                PlatformSupport.prepareEnvironment(builder);
                builder.redirectErrorStream(true);
                Process started = builder.start();
                synchronized (this) {
                    process = started;
                    if (cancelled.get()) PlatformSupport.terminate(started);
                }
                if (settings.timeoutSeconds() > 0) {
                    timeout = TIMER.schedule(() -> {
                        synchronized (this) {
                            if (process != null && process.isAlive()) {
                                timedOut.set(true);
                                cancel();
                            }
                        }
                    }, settings.timeoutSeconds(), TimeUnit.SECONDS);
                }
                if (input == null) started.getOutputStream().close();
                else input.start(started, charset);
                // Clean up descendants when the command exits, even if they retain stdout.
                Thread reaper = new Thread(() -> {
                    try {
                        started.waitFor();
                        PlatformSupport.cleanupAfterExit(started);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }, "uicmd-reaper");
                reaper.setDaemon(true);
                reaper.start();
                try (InputStreamReader reader = new InputStreamReader(started.getInputStream(), charset)) {
                    char[] buffer = new char[4096];
                    int count;
                    while ((count = reader.read(buffer)) != -1) output.accept(new String(buffer, 0, count));
                }
                code = started.waitFor();
            } catch (IOException | RuntimeException ex) {
                // Stopping the process can close stdout while the worker is reading it.
                // Keep the requested stop or timeout as the result in that case.
                if (ex instanceof IOException && cancelled.get()) return;
                LOG.log(Level.WARNING, "Command execution failed", ex);
                error = ex.getMessage();
                cancel();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                cancel();
                error = "Run interrupted";
            } finally {
                if (timeout != null) timeout.cancel(false);
                if (input != null) input.finish();
                finished.accept(code, error);
            }
        }, "uicmd-runner");
        worker.setDaemon(true);
        worker.start();
    }
}
