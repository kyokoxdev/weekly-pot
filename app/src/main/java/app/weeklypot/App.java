package app.weeklypot;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Holds what the screens share: the records, the pictures and one background thread. */
public final class App extends Application {
    private static final long FRESH_MS = 12 * 60 * 60 * 1000L;

    interface Done {
        /** Runs on the main thread. */
        void done(boolean worked);
    }

    final ExecutorService background = Executors.newSingleThreadExecutor();
    final Handler main = new Handler(Looper.getMainLooper());
    Store store;
    Proofs proofs;
    RateSource source = new RateSource(RateSource.ADDRESS);

    @Override
    public void onCreate() {
        super.onCreate();
        store = new Store(this);
        proofs = new Proofs(getFilesDir());
    }

    boolean ratesAreFresh() {
        long age = System.currentTimeMillis() - Long.parseLong(store.get("fetched_at", "0"));
        return age >= 0 && age < FRESH_MS;
    }

    /** Goes online for new rates. This is the only place in the app that does. */
    void updateRates(final Done done) {
        background.execute(new Runnable() {
            @Override
            public void run() {
                boolean worked;
                try {
                    Map<String, Rates.Rate> rates = source.download();
                    store.saveRates(rates, System.currentTimeMillis());
                    worked = true;
                } catch (IOException | RuntimeException e) {
                    worked = false; // The rates saved before stay in use.
                }
                tell(done, worked);
            }
        });
    }

    void tell(final Done done, final boolean worked) {
        main.post(new Runnable() {
            @Override
            public void run() {
                done.done(worked);
            }
        });
    }
}
