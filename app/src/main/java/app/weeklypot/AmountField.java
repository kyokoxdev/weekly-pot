package app.weeklypot;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

/** Puts the thousands commas in while an amount is typed, and keeps to the decimals the currency has. */
final class AmountField implements TextWatcher {
    private final EditText field;
    private int decimals;
    private boolean busy;
    private int typedComma = -1;

    private AmountField(EditText field, int decimals) {
        this.field = field;
        this.decimals = decimals;
    }

    static AmountField attach(EditText field, int decimals) {
        AmountField watcher = new AmountField(field, decimals);
        field.addTextChangedListener(watcher);
        return watcher;
    }

    void setDecimals(int decimals) {
        this.decimals = decimals;
        afterTextChanged(field.getText());
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
        if (!busy) typedComma = count == before + 1 && s.charAt(start + count - 1) == ',' ? start + count - 1 : -1;
    }

    @Override
    public void afterTextChanged(Editable text) {
        if (busy) return;
        busy = true;
        if (typedComma >= 0 && typedComma < text.length()) {
            // Many keyboards, Vietnamese ones among them, only offer a comma for the decimals.
            text.replace(typedComma, typedComma + 1, text.toString().indexOf('.') < 0 ? "." : "");
        }
        typedComma = -1;
        String wanted = Money.clean(text, decimals);
        if (!wanted.contentEquals(text)) {
            int after = 0;
            for (int i = Math.max(0, field.getSelectionEnd()); i < text.length(); i++) {
                if (text.charAt(i) != ',') after++;
            }
            text.replace(0, text.length(), wanted);
            int cursor = text.length();
            while (cursor > 0 && after > 0) {
                if (text.charAt(--cursor) != ',') after--;
            }
            field.setSelection(cursor);
        }
        busy = false;
    }
}
