package app.weeklypot;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

/** Puts the thousands commas in while an amount is typed. */
final class AmountField implements TextWatcher {
    private final EditText field;
    private boolean busy;

    private AmountField(EditText field) {
        this.field = field;
    }

    static void attach(EditText field) {
        field.addTextChangedListener(new AmountField(field));
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {}

    @Override
    public void afterTextChanged(Editable text) {
        if (busy) return;
        long value = Money.parse(text);
        String wanted = value == 0 ? "" : Money.digits(value);
        if (wanted.contentEquals(text)) return;
        int digitsAfterCursor = 0;
        for (int i = Math.max(0, field.getSelectionEnd()); i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) digitsAfterCursor++;
        }
        busy = true;
        text.replace(0, text.length(), wanted);
        busy = false;
        int cursor = text.length();
        while (cursor > 0 && digitsAfterCursor > 0) {
            if (Character.isDigit(text.charAt(--cursor))) digitsAfterCursor--;
        }
        field.setSelection(cursor);
    }
}
