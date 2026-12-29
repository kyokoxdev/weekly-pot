package app.weeklypot;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Everything the app remembers, in one SQLite file in the app's private storage on the phone. */
final class Store extends SQLiteOpenHelper {
    static final String FILE = "weeklypot.db";
    private static final int VERSION = 2;

    Store(Context context) {
        super(context, FILE, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY CHECK (id = 1), start_day TEXT NOT NULL,"
                + " step INTEGER NOT NULL, weeks INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE week (number INTEGER PRIMARY KEY, amount INTEGER NOT NULL, added_on TEXT NOT NULL)");
        db.execSQL("CREATE TABLE extra (id INTEGER PRIMARY KEY AUTOINCREMENT, amount INTEGER NOT NULL,"
                + " note TEXT NOT NULL, added_on TEXT NOT NULL)");
        onUpgrade(db, 1, VERSION);
    }

    /** Runs inside a transaction, so a failed step leaves the old records as they were. Never drop a table here. */
    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (from < 2) {
            // Version 1.0 only knew the dong.
            db.execSQL("ALTER TABLE plan ADD COLUMN currency TEXT NOT NULL DEFAULT 'VND'");
            for (String table : new String[] {"week", "extra"}) {
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN first_amount INTEGER NOT NULL DEFAULT 0");
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN first_currency TEXT NOT NULL DEFAULT 'VND'");
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN proof TEXT");
                db.execSQL("UPDATE " + table + " SET first_amount = amount");
            }
            db.execSQL("CREATE TABLE rate (currency TEXT PRIMARY KEY, per_dollar TEXT NOT NULL, day TEXT NOT NULL)");
            db.execSQL("CREATE TABLE own_rate (pair TEXT PRIMARY KEY, rate TEXT NOT NULL, day TEXT NOT NULL)");
            db.execSQL("CREATE TABLE setting (name TEXT PRIMARY KEY, value TEXT NOT NULL)");
        }
    }

    // The plan

    /** The saved plan. The first call saves a default plan whose week 1 starts today. */
    Plan plan(LocalDate today) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT start_day, step, weeks, currency FROM plan WHERE id = 1", null);
        try {
            if (c.moveToFirst()) {
                return new Plan(LocalDate.parse(c.getString(0)), c.getLong(1), c.getInt(2), Unit.of(c.getString(3)));
            }
        } finally {
            c.close();
        }
        Plan fresh = Plan.startingOn(today);
        savePlan(fresh);
        return fresh;
    }

    /** Saves a plan in the same currency. To change that too, use {@link #changeCurrency}. */
    void savePlan(Plan plan) {
        ContentValues v = new ContentValues();
        v.put("id", 1);
        v.put("start_day", plan.start.toString());
        v.put("step", plan.step);
        v.put("weeks", plan.weeks);
        v.put("currency", plan.unit.code);
        getWritableDatabase().insertWithOnConflict("plan", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /**
     * Saves a plan in another currency and converts every record to it, all or nothing. {@code rate} is how much
     * of the new currency one of the old buys. What was first recorded is kept beside the new amount.
     */
    void changeCurrency(Snapshot now, Plan plan, BigDecimal rate) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Entry week : now.paid.values()) convert(db, week, now.plan.unit, plan.unit, rate);
            for (Entry extra : now.extras) convert(db, extra, now.plan.unit, plan.unit, rate);
            savePlan(plan);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void convert(SQLiteDatabase db, Entry entry, Unit from, Unit to, BigDecimal rate) {
        ContentValues v = new ContentValues();
        v.put("amount", entry.amountIn(from, to, rate));
        update(db, entry, v);
    }

    // The records

    /** Weeks already put in, by number. */
    TreeMap<Integer, Entry> paidWeeks() {
        TreeMap<Integer, Entry> paid = new TreeMap<>();
        for (Entry week : entries(true, "SELECT number, amount, first_amount, first_currency, '', added_on, proof"
                + " FROM week")) {
            paid.put((int) week.id, week);
        }
        return paid;
    }

    /** Side pot entries, newest first. */
    List<Entry> extras() {
        return entries(false, "SELECT id, amount, first_amount, first_currency, note, added_on, proof"
                + " FROM extra ORDER BY added_on DESC, id DESC");
    }

    private List<Entry> entries(boolean weeks, String query) {
        List<Entry> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(query, null);
        try {
            while (c.moveToNext()) {
                list.add(new Entry(c.getLong(0), weeks, c.getLong(1), c.getLong(2), Unit.of(c.getString(3)),
                        c.getString(4), LocalDate.parse(c.getString(5)), c.isNull(6) ? null : c.getString(6)));
            }
        } finally {
            c.close();
        }
        return list;
    }

    private static ContentValues amount(long amount, Unit unit) {
        ContentValues v = new ContentValues();
        v.put("amount", amount);
        v.put("first_amount", amount);
        v.put("first_currency", unit.code);
        return v;
    }

    /** Records a week once. A week that is already in keeps its first amount. */
    boolean addWeek(int number, long amount, Unit unit, LocalDate day) {
        ContentValues v = amount(amount, unit);
        v.put("number", number);
        v.put("added_on", day.toString());
        return getWritableDatabase().insertWithOnConflict("week", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    /** Adds to the side pot and returns the new entry's id. */
    long addExtra(long amount, Unit unit, String note, LocalDate day) {
        ContentValues v = amount(amount, unit);
        v.put("note", note);
        v.put("added_on", day.toString());
        return getWritableDatabase().insertOrThrow("extra", null, v);
    }

    void changeExtra(Entry entry, long amount, Unit unit, String note) {
        // An untouched amount keeps what it was first recorded as.
        ContentValues v = amount == entry.amount ? new ContentValues() : amount(amount, unit);
        v.put("note", note);
        update(getWritableDatabase(), entry, v);
    }

    void remove(Entry entry) {
        getWritableDatabase().delete(table(entry.week), key(entry.week), new String[] {String.valueOf(entry.id)});
    }

    private static void update(SQLiteDatabase db, Entry entry, ContentValues v) {
        db.update(table(entry.week), v, key(entry.week), new String[] {String.valueOf(entry.id)});
    }

    private static String table(boolean week) {
        return week ? "week" : "extra";
    }

    private static String key(boolean week) {
        return week ? "number = ?" : "id = ?";
    }

    // Transfer pictures

    /** Links a picture to an entry. False when the entry is gone. */
    boolean setProof(boolean week, long id, String file) {
        ContentValues v = new ContentValues();
        v.put("proof", file);
        return getWritableDatabase().update(table(week), v, key(week), new String[] {String.valueOf(id)}) == 1;
    }

    /** The file name of an entry's picture, or null. */
    String proof(boolean week, long id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT proof FROM " + table(week) + " WHERE " + key(week),
                new String[] {String.valueOf(id)});
        try {
            return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : null;
        } finally {
            c.close();
        }
    }

    /** The file names of every picture that belongs to an entry. */
    Set<String> proofs() {
        Set<String> files = new HashSet<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT proof FROM week WHERE proof IS NOT NULL"
                + " UNION SELECT proof FROM extra WHERE proof IS NOT NULL", null);
        try {
            while (c.moveToNext()) files.add(c.getString(0));
        } finally {
            c.close();
        }
        return files;
    }

    // Exchange rates

    Rates rates() {
        return new Rates(rates("SELECT currency, per_dollar, day FROM rate", false),
                rates("SELECT pair, rate, day FROM own_rate", true));
    }

    private Map<String, Rates.Rate> rates(String query, boolean own) {
        Map<String, Rates.Rate> rates = new HashMap<>();
        Cursor c = getReadableDatabase().rawQuery(query, null);
        try {
            while (c.moveToNext()) {
                rates.put(c.getString(0),
                        new Rates.Rate(new BigDecimal(c.getString(1)), LocalDate.parse(c.getString(2)), own));
            }
        } finally {
            c.close();
        }
        return rates;
    }

    /** Keeps downloaded rates. A currency that is missing this time keeps its older rate and date. */
    void saveRates(Map<String, Rates.Rate> rates, long fetchedAt) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Map.Entry<String, Rates.Rate> rate : rates.entrySet()) {
                putRate(db, "rate", "currency", "per_dollar", rate.getKey(), rate.getValue());
            }
            set("fetched_at", String.valueOf(fetchedAt));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    void saveOwnRate(Unit from, Unit to, BigDecimal rate, LocalDate day) {
        forgetOwnRate(from, to);
        putRate(getWritableDatabase(), "own_rate", "pair", "rate", Rates.pair(from, to),
                new Rates.Rate(rate, day, true));
    }

    void forgetOwnRate(Unit from, Unit to) {
        getWritableDatabase().delete("own_rate", "pair IN (?, ?)",
                new String[] {Rates.pair(from, to), Rates.pair(to, from)});
    }

    private static void putRate(SQLiteDatabase db, String table, String key, String value, String name,
            Rates.Rate rate) {
        ContentValues v = new ContentValues();
        v.put(key, name);
        v.put(value, rate.value.toPlainString());
        v.put("day", rate.day.toString());
        db.insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // Small settings

    String get(String name, String otherwise) {
        Cursor c = getReadableDatabase().rawQuery("SELECT value FROM setting WHERE name = ?", new String[] {name});
        try {
            return c.moveToFirst() ? c.getString(0) : otherwise;
        } finally {
            c.close();
        }
    }

    void set(String name, String value) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("value", value);
        getWritableDatabase().insertWithOnConflict("setting", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }
}
