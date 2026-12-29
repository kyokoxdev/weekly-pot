package app.weeklypot;

import android.widget.EditText;
import android.widget.TextView;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * A field to type an exchange rate in. It asks for the direction that reads best: 1 USD in VND and not 1 VND in
 * USD, whichever way the money goes.
 */
final class RateField {
    static final int DECIMALS = 10;

    private final Unit from;
    private final Unit to;
    private final EditText field;
    private boolean turned;

    RateField(Screen screen, TextView label, EditText field, Unit from, Unit to, Rates.Rate rate) {
        this.from = from;
        this.to = to;
        this.field = field;
        // With no rate to go by, the currency without decimals is usually the smaller one.
        turned = rate == null ? from.decimals < to.decimals : rate.value.compareTo(BigDecimal.ONE) < 0;
        label.setText(screen.getString(R.string.rate_label, first().code, second().code));
        AmountField.attach(field, DECIMALS);
        fill(rate);
    }

    void fill(Rates.Rate rate) {
        if (rate == null) return;
        field.setText(Money.rate(turned ? rate.turned().value : rate.value));
        field.setSelection(field.length());
    }

    /** The currency that the typed rate is for one of. */
    Unit first() {
        return turned ? to : from;
    }

    Unit second() {
        return turned ? from : to;
    }

    /** What was typed, for one {@link #first}. Zero when there is nothing. */
    BigDecimal typed() {
        return Money.number(field.getText(), DECIMALS);
    }

    /** How much {@code to} one {@code from} buys at the typed rate, or null. */
    BigDecimal value() {
        BigDecimal typed = typed();
        if (typed.signum() <= 0) return null;
        return turned ? BigDecimal.ONE.divide(typed, MathContext.DECIMAL64) : typed;
    }
}
