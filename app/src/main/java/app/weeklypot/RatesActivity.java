package app.weeklypot;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The exchange rate calculator. */
public final class RatesActivity extends Screen {
    static final String AMOUNT = "amount";
    static final String NOTE = "note";

    private Unit pot;
    private Unit from;
    private Unit to;
    private Rates rates;
    private long result;

    private EditText amount;
    private AmountField typing;
    private Button fromButton;
    private Button toButton;
    private Button add;
    private Button own;
    private Button update;
    private TextView resultText;
    private TextView line;
    private TextView day;
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.rates);
        View frame = findViewById(R.id.frame);
        keepClearOfBars(frame, ((android.view.ViewGroup) frame).getChildAt(0));
        closeOn(findViewById(R.id.back));

        pot = app().store.plan(LocalDate.now()).unit;
        from = saved("calc_from", pot == Unit.USD ? Unit.VND : Unit.USD);
        to = saved("calc_to", pot);

        amount = findViewById(R.id.rates_amount);
        fromButton = findViewById(R.id.rates_from);
        toButton = findViewById(R.id.rates_to);
        add = findViewById(R.id.rates_add);
        own = findViewById(R.id.rates_own);
        update = findViewById(R.id.rates_update);
        resultText = findViewById(R.id.rates_result);
        line = findViewById(R.id.rates_line);
        day = findViewById(R.id.rates_day);
        status = findViewById(R.id.rates_status);

        typing = AmountField.attach(amount, from.decimals);
        amount.setText(state == null ? "1" : state.getString(AMOUNT));
        amount.setSelection(amount.length());
        amount.addTextChangedListener(new Changed() {
            @Override
            public void afterTextChanged(Editable s) {
                calculate();
            }
        });
        fromButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickCurrency(new Picked() {
                    @Override
                    public void picked(Unit unit) {
                        use(unit, unit == to ? from : to);
                    }
                });
            }
        });
        toButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickCurrency(new Picked() {
                    @Override
                    public void picked(Unit unit) {
                        use(unit == from ? to : from, unit);
                    }
                });
            }
        });
        findViewById(R.id.rates_swap).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                use(to, from);
            }
        });
        update.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                update();
            }
        });
        own.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                typeRate();
            }
        });
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addToSidePot();
            }
        });

        rates = app().store.rates();
        calculate();
        if (!app().ratesAreFresh()) update();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(AMOUNT, amount.getText().toString());
    }

    private Unit saved(String name, Unit otherwise) {
        Unit unit = Unit.find(app().store.get(name, otherwise.code));
        return unit == null ? otherwise : unit;
    }

    private void use(Unit newFrom, Unit newTo) {
        from = newFrom;
        to = newTo;
        app().store.set("calc_from", from.code);
        app().store.set("calc_to", to.code);
        typing.setDecimals(from.decimals);
        calculate();
    }

    private void calculate() {
        fromButton.setText(from.toString());
        fromButton.setContentDescription(getString(R.string.rates_from) + ", " + from);
        toButton.setText(to.toString());
        toButton.setContentDescription(getString(R.string.rates_to) + ", " + to);

        Rates.Rate rate = rates.find(from, to);
        long typed = Money.parse(amount.getText(), from);
        result = 0;
        if (rate == null) {
            resultText.setText("");
            line.setText(R.string.rates_none);
            day.setText("");
        } else {
            try {
                result = Money.convert(typed, from, to, rate.value);
                resultText.setText(Money.format(result, to));
            } catch (ArithmeticException e) {
                resultText.setText("");
            }
            boolean turn = rate.value.compareTo(BigDecimal.ONE) < 0;
            line.setText(getString(R.string.rates_line, (turn ? to : from).code,
                    Money.rate(turn ? rate.turned().value : rate.value), (turn ? from : to).code));
            day.setText(rate.day == null ? "" : getString(rate.own ? R.string.rates_own_day : R.string.rates_day,
                    LONG_DAY.format(rate.day)));
        }
        boolean fits = to == pot && from != to && result >= 1 && result <= pot.most();
        add.setVisibility(fits ? View.VISIBLE : View.GONE);
        if (fits) add.setText(getString(R.string.rates_add, Money.format(result, to)));
        own.setEnabled(from != to);
    }

    private void update() {
        update.setEnabled(false);
        status.setText(R.string.rates_updating);
        app().updateRates(new App.Done() {
            @Override
            public void done(boolean worked) {
                if (isDestroyed()) return;
                update.setEnabled(true);
                status.setText(worked ? R.string.rates_updated : R.string.rates_failed);
                rates = app().store.rates();
                calculate();
            }
        });
    }

    private void typeRate() {
        View form = getLayoutInflater().inflate(R.layout.dialog_rate, null);
        final EditText field = form.findViewById(R.id.rate);
        final Rates.Rate rate = rates.find(from, to);
        final RateField typed = new RateField(this, (TextView) form.findViewById(R.id.rate_label), field, from, to,
                rate);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(R.string.rates_own).setView(form)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, null);
        if (rate != null && rate.own) {
            builder.setNeutralButton(R.string.rates_online, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    app().store.forgetOwnRate(from, to);
                    rates = app().store.rates();
                    calculate();
                }
            });
        }
        show(builder, true);
        field.requestFocus();
        onPositive(dialog, new Runnable() {
            @Override
            public void run() {
                if (typed.typed().signum() <= 0) {
                    field.setError(getString(R.string.rate_wrong));
                    return;
                }
                app().store.saveOwnRate(typed.first(), typed.second(), typed.typed(), LocalDate.now());
                rates = app().store.rates();
                dialog.dismiss();
                calculate();
            }
        });
    }

    private void addToSidePot() {
        String note = getString(R.string.rates_note,
                Money.format(Money.parse(amount.getText(), from), from).replace('\u00A0', ' '),
                line.getText());
        setResult(RESULT_OK, new Intent().putExtra(AMOUNT, result).putExtra(NOTE, note));
        finish();
    }
}
