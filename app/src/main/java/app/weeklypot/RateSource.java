package app.weeklypot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

/**
 * Downloads reference rates from Frankfurter (frankfurter.dev), which blends the rates central banks publish.
 * It needs no account or key. The request is the same for everyone: every rate against the US dollar. So it says
 * nothing about the person's savings, not even which currencies they use.
 */
class RateSource {
    static final String ADDRESS = "https://api.frankfurter.dev/v2/rates?base=USD";
    private static final int TIMEOUT_MS = 15_000;
    private static final int MOST_BYTES = 1_000_000;

    private final String address;

    RateSource(String address) {
        this.address = address;
    }

    /** Blocks until the rates are in, so call it off the main thread. */
    Map<String, Rates.Rate> download() throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(address).openConnection();
        try {
            http.setConnectTimeout(TIMEOUT_MS);
            http.setReadTimeout(TIMEOUT_MS);
            http.setRequestProperty("Accept", "application/json");
            // Android's own value would name the phone's model.
            http.setRequestProperty("User-Agent", "WeeklyPot");
            if (http.getResponseCode() != 200) throw new IOException("HTTP " + http.getResponseCode());
            InputStream in = http.getInputStream();
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                body.write(buffer, 0, n);
                if (body.size() > MOST_BYTES) throw new IOException("answer too long");
            }
            return read(body.toString("UTF-8"));
        } finally {
            http.disconnect();
        }
    }

    /** Reads rows like {"date":"2026-12-29","base":"USD","quote":"VND","rate":25980}. Skips what it can't use. */
    static Map<String, Rates.Rate> read(String json) throws IOException {
        Map<String, Rates.Rate> rates = new HashMap<>();
        LocalDate newest = null;
        try {
            JSONArray rows = new JSONArray(json);
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String code = row.getString("quote");
                if (Unit.find(code) == null || !"USD".equals(row.getString("base"))) continue;
                BigDecimal value = new BigDecimal(row.get("rate").toString());
                LocalDate day = LocalDate.parse(row.getString("date"));
                if (value.signum() <= 0) continue;
                rates.put(code, new Rates.Rate(value, day, false));
                if (newest == null || day.isAfter(newest)) newest = day;
            }
        } catch (JSONException | NumberFormatException | DateTimeParseException e) {
            throw new IOException("answer not understood", e);
        }
        if (rates.isEmpty()) throw new IOException("no rates in the answer");
        rates.put("USD", new Rates.Rate(BigDecimal.ONE, newest, false));
        return rates;
    }
}
