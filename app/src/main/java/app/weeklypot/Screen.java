package app.weeklypot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Insets;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the app's screens have in common. */
abstract class Screen extends Activity {
    static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    static final DateTimeFormatter LONG_DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    /** The open dialog, and the one that can open on top of it. */
    AlertDialog dialog;
    AlertDialog upper;

    interface Picked {
        void picked(Unit unit);
    }

    /** A watcher that only cares that the text changed. */
    abstract static class Changed implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {}
    }

    final App app() {
        return (App) getApplication();
    }

    @Override
    protected void onDestroy() {
        if (upper != null) upper.dismiss();
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    /**
     * Android 15 and later draw apps behind the status and navigation bars. {@code frame} stays clear of the top
     * and sides, {@code bottoms} of the bottom one and the keyboard.
     */
    static void keepClearOfBars(final View frame, final View... bottoms) {
        final int[] own = new int[bottoms.length];
        for (int i = 0; i < own.length; i++) own[i] = bottoms[i].getPaddingBottom();
        frame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int below;
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    below = Math.max(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom);
                    frame.setPadding(bars.left, bars.top, bars.right, 0);
                } else {
                    below = insets.getSystemWindowInsetBottom();
                    frame.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(), 0);
                }
                for (int i = 0; i < own.length; i++) {
                    View b = bottoms[i];
                    b.setPadding(b.getPaddingLeft(), b.getPaddingTop(), b.getPaddingRight(), own[i] + below);
                }
                return insets;
            }
        });
    }

    final void closeOn(View back) {
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    final void show(AlertDialog.Builder builder, boolean keyboard) {
        if (dialog != null) dialog.dismiss();
        dialog = open(builder, keyboard);
    }

    final void showUpper(AlertDialog.Builder builder, boolean keyboard) {
        if (upper != null) upper.dismiss();
        upper = open(builder, keyboard);
    }

    private static AlertDialog open(AlertDialog.Builder builder, boolean keyboard) {
        AlertDialog made = builder.create();
        if (keyboard) {
            made.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        made.show();
        return made;
    }

    /** Runs {@code action} instead of closing the dialog, so that a wrong entry keeps the form open. */
    static void onPositive(AlertDialog open, final Runnable action) {
        open.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
    }

    /** The amount typed in {@code field}, or 0 with an error shown on it. */
    final long amountIn(EditText field, Unit unit) {
        long value = Money.parse(field.getText(), unit);
        if (value >= 1 && value <= unit.most()) return value;
        field.setError(getString(R.string.amount_wrong, Money.format(1, unit), Money.format(unit.most(), unit)));
        field.requestFocus();
        return 0;
    }

    /** Every currency, with a search box above. */
    final void pickCurrency(final Picked done) {
        View form = getLayoutInflater().inflate(R.layout.dialog_currency, null);
        final EditText find = form.findViewById(R.id.currency_find);
        ListView list = form.findViewById(R.id.currency_list);
        final ArrayAdapter<Unit> found = new ArrayAdapter<Unit>(this, R.layout.currency_row,
                new ArrayList<>(Unit.all())) {
            @Override
            public View getView(int position, View old, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, old, parent);
                row.setText(getItem(position).toString());
                return row;
            }
        };
        list.setAdapter(found);
        find.addTextChangedListener(new Changed() {
            @Override
            public void afterTextChanged(Editable text) {
                List<Unit> units = matching(text.toString());
                found.clear();
                found.addAll(units);
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Unit unit = found.getItem(position);
                upper.dismiss();
                done.picked(unit);
            }
        });
        showUpper(new AlertDialog.Builder(this).setTitle(R.string.currency).setView(form)
                .setNegativeButton(R.string.cancel, null), false);
    }

    static List<Unit> matching(String typed) {
        String wanted = plain(typed.trim());
        List<Unit> units = new ArrayList<>();
        for (Unit unit : Unit.all()) {
            if (plain(unit.code + " " + unit.name).contains(wanted)) units.add(unit);
        }
        return units;
    }

    /** Lower case without accents, so that "krona" also finds "Kr\u00f3na". */
    private static String plain(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
