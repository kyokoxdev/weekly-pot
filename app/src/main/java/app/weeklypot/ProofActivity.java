package app.weeklypot;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

/** One transfer picture on the whole screen. */
public final class ProofActivity extends Screen {
    static final String FILE = "file";
    private static final int MOST_PIXELS = 12_000_000;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.proof_full);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        View decor = getWindow().getDecorView();
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            decor.getWindowInsetsController().setSystemBarsAppearance(0, light);
        } else {
            decor.setSystemUiVisibility(0);
        }
        final ZoomView view = findViewById(R.id.picture);
        keepClearOfBars(findViewById(R.id.frame), view);
        closeOn(findViewById(R.id.back));

        final File file = app().proofs.file(getIntent().getStringExtra(FILE));
        app().background.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap loaded = null;
                try {
                    loaded = Proofs.load(file, MOST_PIXELS);
                } catch (IOException e) {
                    // Said below.
                }
                final Bitmap picture = loaded;
                app().main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        if (picture != null) view.show(picture);
                        else Toast.makeText(ProofActivity.this, R.string.proof_failed, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }
}
