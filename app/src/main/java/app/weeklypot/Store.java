package app.weeklypot;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Everything the app remembers, in one SQLite file in the app's private storage on the phone. */
final class Store extends SQLiteOpenHelper {
    static final String FILE = "weeklypot.db";
    private static final int VERSION = 1;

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
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        // Version 1 is the only one so far. A later version must alter the tables here, never drop them.
    }

    /** The saved plan. The first call saves a default plan whose week 1 starts today. */
    Plan plan(LocalDate today) {
        Cursor c = getReadableDatabase().rawQuery("SELECT start_day, step, weeks FROM plan WHERE id = 1", null);
        try {
            if (c.moveToFirst()) {
                return new Plan(LocalDate.parse(c.getString(0)), c.getLong(1), c.getInt(2));
            }
        } finally {
            c.close();
        }
        Plan fresh = Plan.startingOn(today);
        savePlan(fresh);
        return fresh;
    }

    void savePlan(Plan plan) {
        ContentValues v = new ContentValues();
        v.put("id", 1);
        v.put("start_day", plan.start.toString());
        v.put("step", plan.step);
        v.put("weeks", plan.weeks);
        getWritableDatabase().insertWithOnConflict("plan", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Weeks already put in, with the amount recorded at the time. */
    TreeMap<Integer, Long> paidWeeks() {
        TreeMap<Integer, Long> paid = new TreeMap<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT number, amount FROM week", null);
        try {
            while (c.moveToNext()) paid.put(c.getInt(0), c.getLong(1));
        } finally {
            c.close();
        }
        return paid;
    }

    /** Records a week once. A week that is already in keeps its first amount. */
    boolean addWeek(int number, long amount, LocalDate day) {
        ContentValues v = new ContentValues();
        v.put("number", number);
        v.put("amount", amount);
        v.put("added_on", day.toString());
        return getWritableDatabase().insertWithOnConflict("week", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    void removeWeek(int number) {
        getWritableDatabase().delete("week", "number = ?", new String[] {String.valueOf(number)});
    }

    /** Side pot entries, newest first. */
    List<Extra> extras() {
        List<Extra> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, amount, note, added_on FROM extra ORDER BY added_on DESC, id DESC", null);
        try {
            while (c.moveToNext()) {
                list.add(new Extra(c.getLong(0), c.getLong(1), c.getString(2), LocalDate.parse(c.getString(3))));
            }
        } finally {
            c.close();
        }
        return list;
    }

    void addExtra(long amount, String note, LocalDate day) {
        ContentValues v = new ContentValues();
        v.put("amount", amount);
        v.put("note", note);
        v.put("added_on", day.toString());
        getWritableDatabase().insertOrThrow("extra", null, v);
    }

    void changeExtra(long id, long amount, String note) {
        ContentValues v = new ContentValues();
        v.put("amount", amount);
        v.put("note", note);
        getWritableDatabase().update("extra", v, "id = ?", new String[] {String.valueOf(id)});
    }

    void removeExtra(long id) {
        getWritableDatabase().delete("extra", "id = ?", new String[] {String.valueOf(id)});
    }
}
