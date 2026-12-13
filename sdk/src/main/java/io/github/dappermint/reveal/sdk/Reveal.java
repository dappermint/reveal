package io.github.dappermint.reveal.sdk;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

/**
 * One closeable, asynchronous connection to Reveal. Call on the main thread.
 * Events also arrive on the main thread. Each request returns its own positive ID.
 */
public final class Reveal implements AutoCloseable {
    public static final String HOST = "io.github.dappermint.reveal";
    public static final int VERSION = 1;
    public static final int OPEN = 1, PLAY = 2, STOP = 3, CLOSE = 4;

    public enum Status {
        READY(1), ACCEPTED(2), COMPLETE(3), INTERRUPTED(4), STOPPED(5),
        NEEDS_ACCESS(10), DISABLED(11), OFFLINE(12), UNSUPPORTED(13), SUPPRESSED(14),
        BUSY(15), RATE_LIMITED(16), INVALID(17), INCOMPATIBLE(18),
        UNAVAILABLE(19), DISCONNECTED(20);

        public final int code;
        Status(int code) { this.code = code; }

        public static Status fromCode(int code) {
            for (Status status : values()) if (status.code == code) return status;
            return INCOMPATIBLE;
        }
    }

    public interface Listener {
        /** ID zero refers to connection events. A channel count of zero means unknown. */
        void onEvent(long requestId, Status status, int channels);
    }

    /** Launch for result from a visible Activity. Reveal obtains your identity from Android. */
    public static Intent accessIntent() {
        return new Intent().setClassName(HOST, HOST + ".AccessActivity");
    }

    /** Resolves to the installed host launcher, or null if the host is missing. */
    public static Intent hostIntent(Context context) {
        return context.getPackageManager().getLaunchIntentForPackage(HOST);
    }

    private final Context app;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private IRevealService service;
    private boolean bound, closed;
    private long nextId = 1;

    private final IRevealListener callback = new IRevealListener.Stub() {
        @Override public void onEvent(long id, int status, int channels) {
            emit(id, Status.fromCode(status), channels);
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (closed) return;
            service = IRevealService.Stub.asInterface(binder);
            send(OPEN, 0, null);
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            emit(0, Status.DISCONNECTED, 0);
        }
        @Override public void onNullBinding(ComponentName name) {
            unbind();
            emit(0, Status.UNAVAILABLE, 0);
        }
        @Override public void onBindingDied(ComponentName name) {
            unbind();
            emit(0, Status.DISCONNECTED, 0);
        }
    };

    private Reveal(Context context, Listener events) {
        app = context.getApplicationContext();
        listener = java.util.Objects.requireNonNull(events);
    }

    /** Binds and checks access without opening UI or turning on lights. */
    public static Reveal connect(Context context, Listener events) {
        requireMain();
        Reveal client = new Reveal(context, events);
        client.bind();
        return client;
    }

    private void bind() {
        Intent intent = new Intent().setClassName(HOST, HOST + ".RevealService");
        try {
            bound = app.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (bound) return;
        } catch (SecurityException ignored) {
            // Host restrictions or a disabled component.
        }
        // Android may register a dispatcher even when bindService returns false.
        try { app.unbindService(connection); } catch (IllegalArgumentException ignored) { }
        emit(0, Status.UNAVAILABLE, 0);
    }

    /** Recheck access and renderer availability after returning from setup or consent. */
    public void refresh() {
        checkOpen();
        if (service != null) send(OPEN, 0, null);
        else if (!bound) bind();
    }

    public long play(Effect effect) {
        checkOpen();
        long id = nextId++;
        send(PLAY, id, effect.encode());
        return id;
    }

    public long show(Frame frame, int durationMs) {
        return play(Effect.hold(frame, durationMs));
    }

    /** Stops only this session's active output. */
    public long stop() {
        checkOpen();
        long id = nextId++;
        send(STOP, id, null);
        return id;
    }

    private void send(int command, long id, int[] data) {
        if (service != null) {
            try {
                service.request(VERSION, command, id, data, callback);
                return;
            } catch (RemoteException | SecurityException ignored) {
                unbind();
            }
        }
        emit(id, Status.DISCONNECTED, 0);
    }

    private void emit(long id, Status status, int channels) {
        main.post(() -> {
            if (!closed) listener.onEvent(id, status, channels);
        });
    }

    private void unbind() {
        if (bound) app.unbindService(connection);
        service = null;
        bound = false;
    }

    private static void requireMain() {
        if (Looper.myLooper() != Looper.getMainLooper())
            throw new IllegalStateException("Call Reveal on the main thread");
    }

    private void checkOpen() {
        requireMain();
        if (closed) throw new IllegalStateException("Session closed");
    }

    @Override public void close() {
        requireMain();
        if (closed) return;
        closed = true;
        if (service != null) send(CLOSE, 0, null);
        unbind();
    }
}
