package my.clock;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int BLUE = 0xFF2979FF;
    static final String[] TABS = {"Alarm", "World", "Stopwatch", "Timer"};
    static final String[] DAYS = {"রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি"};
    int tab = 0;
    JSONObject editing;
    LinearLayout body, bar;
    TextView live;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() {
        public void run() {
            SharedPreferences p = Store.p(MainActivity.this);
            if (live != null && tab == 2) live.setText(fmt(elapsed(), true));
            if (live != null && tab == 3) {
                long end = p.getLong("timerEnd", 0);
                if (end > 0) live.setText(fmt(Math.max(0, end - System.currentTimeMillis() + 999), false));
                else if (live.getTag() != null) draw();
            }
            h.postDelayed(this, 50);
        }
    };

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        LinearLayout root = column();
        root.setBackgroundColor(Color.WHITE);
        body = column();
        body.setPadding(40, 30, 40, 0);
        bar = new LinearLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bar);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }
    protected void onResume() { super.onResume(); draw(); h.post(tick); }
    protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    TextView text(ViewGroup parent, String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.BLACK);
        t.setPadding(0, 16, 0, 16);
        parent.addView(t);
        return t;
    }
    Button button(ViewGroup parent, String s, Runnable r) {
        Button x = new Button(this);
        x.setText(s);
        x.setAllCaps(false);
        x.setOnClickListener(v -> r.run());
        parent.addView(x);
        return x;
    }
    LinearLayout scroller() {
        ScrollView s = new ScrollView(this);
        LinearLayout l = column();
        s.addView(l);
        body.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        return l;
    }

    void draw() {
        body.removeAllViews();
        bar.removeAllViews();
        live = null;
        for (int i = 0; i < 4; i++) {
            int n = i;
            TextView t = text(bar, TABS[i], 15);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, 40, 0, 40);
            t.setTextColor(i == tab ? BLUE : Color.GRAY);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            t.setOnClickListener(v -> { tab = n; draw(); });
        }
        text(body, TABS[tab], 32);
        if (tab == 0) alarms();
        else if (tab == 1) world();
        else if (tab == 2) stopwatch();
        else timer();
    }

    void alarms() {
        LinearLayout list = scroller();
        JSONArray a = Store.alarms(this);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = column();
            text(info, String.format(Locale.US, "%02d:%02d", o.optInt("h"), o.optInt("m")), 36).setPadding(0, 16, 0, 0);
            text(info, days(o.optInt("days")) + "  " + o.optString("note"), 15).setTextColor(Color.GRAY);
            info.setOnClickListener(v -> edit(o));
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            Switch sw = new Switch(this);
            sw.setChecked(o.optBoolean("on"));
            sw.setOnCheckedChangeListener((v, on) -> {
                set(o, "on", on);
                Store.put(this, o, false);
                Store.schedule(this, o);
                if (!on) Store.cancel(this, Store.SNOOZE + o.optInt("id"));
            });
            row.addView(sw);
            list.addView(row);
        }
        button(body, "+ নতুন Alarm", () -> edit(null));
    }
    String days(int mask) {
        if (mask == 0) return "একবার";
        if (mask == 127) return "প্রতিদিন";
        String s = "";
        for (int i = 0; i < 7; i++) if ((mask & 1 << i) != 0) s += DAYS[i] + " ";
        return s;
    }
    static void set(JSONObject o, String k, Object v) { try { o.put(k, v); } catch (JSONException e) {} }

    void edit(JSONObject old) {
        JSONObject o;
        try {
            o = old == null ? new JSONObject().put("id", (int) (System.currentTimeMillis() / 1000 % 900000000) + 10)
                .put("h", 6).put("m", 0) : new JSONObject(old.toString());
        } catch (JSONException e) { return; }
        editing = o;
        ScrollView s = new ScrollView(this);
        LinearLayout f = column();
        f.setPadding(48, 24, 48, 0);
        s.addView(f);
        Button time = button(f, "", () -> {});
        time.setTextSize(36);
        time.setText(String.format(Locale.US, "%02d:%02d", o.optInt("h"), o.optInt("m")));
        time.setOnClickListener(v -> new TimePickerDialog(this, (tp, hh, mm) -> {
            set(o, "h", hh);
            set(o, "m", mm);
            time.setText(String.format(Locale.US, "%02d:%02d", hh, mm));
        }, o.optInt("h"), o.optInt("m"), false).show());
        EditText note = new EditText(this);
        note.setHint("Note লিখুন");
        note.setText(o.optString("note"));
        f.addView(note);
        CheckBox[] day = new CheckBox[7];
        for (int i = 0; i < 7; i++) {
            day[i] = new CheckBox(this);
            day[i].setText(DAYS[i]);
            day[i].setChecked((o.optInt("days") & 1 << i) != 0);
            f.addView(day[i]);
        }
        CheckBox vib = new CheckBox(this);
        vib.setText("Vibration");
        vib.setChecked(o.optBoolean("vib", true));
        f.addView(vib);
        int[] sizes = {22, 30, 44}, snoozes = {0, 5, 10, 15}, colors = {Color.BLACK, 0xFF0D47A1, 0xFF1B5E20, 0xFFB71C1C, 0xFF4A148C};
        Spinner size = spinner(f, "Note-এর লেখার আকার", new String[]{"ছোট", "মাঝারি", "বড়"}, sizes, o.optInt("size", 30));
        Spinner color = spinner(f, "Alarm screen-এর রং", new String[]{"কালো", "নীল", "সবুজ", "লাল", "বেগুনি"}, colors, o.optInt("color", Color.BLACK));
        Spinner snooze = spinner(f, "Snooze (মিনিট)", new String[]{"বন্ধ", "5", "10", "15"}, snoozes, o.optInt("snooze", 5));
        button(f, "Ringtone বাছাই", () -> startActivityForResult(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM), 2));
        AlertDialog.Builder d = new AlertDialog.Builder(this).setView(s).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (x, w) -> {
                int mask = 0;
                for (int i = 0; i < 7; i++) if (day[i].isChecked()) mask |= 1 << i;
                set(o, "note", note.getText().toString());
                set(o, "days", mask);
                set(o, "vib", vib.isChecked());
                set(o, "size", sizes[size.getSelectedItemPosition()]);
                set(o, "color", colors[color.getSelectedItemPosition()]);
                set(o, "snooze", snoozes[snooze.getSelectedItemPosition()]);
                set(o, "on", true);
                Store.cancel(this, Store.SNOOZE + o.optInt("id"));
                Store.put(this, o, false);
                Store.schedule(this, o);
                draw();
            });
        if (old != null) d.setNeutralButton("Delete", (x, w) -> {
            Store.cancel(this, o.optInt("id"));
            Store.cancel(this, Store.SNOOZE + o.optInt("id"));
            Store.put(this, o, true);
            draw();
        });
        d.show();
    }
    Spinner spinner(LinearLayout f, String label, String[] names, int[] values, int current) {
        text(f, label, 14);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        for (int i = 0; i < values.length; i++) if (values[i] == current) s.setSelection(i);
        f.addView(s);
        return s;
    }
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != 2 || data == null || editing == null) return;
        Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        set(editing, "tone", u == null ? "" : u.toString());
    }

    void world() {
        LinearLayout list = scroller();
        Set<String> zones = new TreeSet<>(Store.p(this).getStringSet("zones", new HashSet<>(Arrays.asList("Asia/Dhaka", "Europe/London", "America/New_York"))));
        for (String z : zones) {
            TextView name = text(list, z.substring(z.lastIndexOf('/') + 1).replace('_', ' '), 16);
            TextClock c = new TextClock(this);
            c.setTimeZone(z);
            c.setTextSize(36);
            c.setTextColor(Color.BLACK);
            list.addView(c);
            name.setOnLongClickListener(v -> { zones.remove(z); saveZones(zones); return true; });
        }
        text(list, "মুছতে শহরের নাম চেপে ধরুন", 12).setTextColor(Color.GRAY);
        button(body, "+ শহর যোগ করুন", () -> {
            String[] all = TimeZone.getAvailableIDs();
            EditText q = new EditText(this);
            q.setHint("যেমন Tokyo");
            new AlertDialog.Builder(this).setView(q).setPositiveButton("খুঁজুন", (d, w) -> {
                String key = q.getText().toString().trim().toLowerCase().replace(' ', '_');
                List<String> hit = new ArrayList<>();
                for (String z : all) if (z.toLowerCase().contains(key)) hit.add(z);
                String[] items = hit.toArray(new String[0]);
                new AlertDialog.Builder(this).setTitle(items.length == 0 ? "পাওয়া যায়নি" : "বেছে নিন")
                    .setItems(items, (d2, i) -> { zones.add(items[i]); saveZones(zones); }).show();
            }).show();
        });
    }
    void saveZones(Set<String> z) { Store.p(this).edit().putStringSet("zones", new HashSet<>(z)).apply(); draw(); }

    long elapsed() {
        SharedPreferences p = Store.p(this);
        long start = p.getLong("swStart", 0);
        return p.getLong("swSaved", 0) + (start == 0 ? 0 : System.currentTimeMillis() - start);
    }
    static String fmt(long ms, boolean centi) {
        long s = ms / 1000;
        String t = String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return centi ? t + String.format(Locale.US, ".%02d", ms / 10 % 100) : t;
    }
    void stopwatch() {
        SharedPreferences p = Store.p(this);
        boolean running = p.getLong("swStart", 0) != 0;
        live = text(body, fmt(elapsed(), true), 48);
        button(body, running ? "Pause" : "Start", () -> {
            if (running) p.edit().putLong("swSaved", elapsed()).remove("swStart").apply();
            else p.edit().putLong("swStart", System.currentTimeMillis()).apply();
            draw();
        });
        button(body, running ? "Lap" : "Reset", () -> {
            if (running) p.edit().putString("laps", fmt(elapsed(), true) + "\n" + p.getString("laps", "")).apply();
            else p.edit().remove("swSaved").remove("laps").apply();
            draw();
        });
        text(scroller(), p.getString("laps", ""), 20);
    }
    void timer() {
        SharedPreferences p = Store.p(this);
        if (p.getLong("timerEnd", 0) > System.currentTimeMillis()) {
            live = text(body, "", 56);
            live.setTag("running");
            button(body, "Cancel", () -> { Store.cancel(this, Store.TIMER); p.edit().remove("timerEnd").apply(); draw(); });
            return;
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        NumberPicker[] n = new NumberPicker[3];
        for (int i = 0; i < 3; i++) {
            n[i] = new NumberPicker(this);
            n[i].setMaxValue(i == 0 ? 23 : 59);
            row.addView(n[i]);
            text(row, new String[]{"ঘণ্টা ", "মিনিট ", "সেকেন্ড"}[i], 14);
        }
        body.addView(row);
        button(body, "Start", () -> {
            long ms = (n[0].getValue() * 3600L + n[1].getValue() * 60 + n[2].getValue()) * 1000;
            if (ms == 0) return;
            long end = System.currentTimeMillis() + ms;
            p.edit().putLong("timerEnd", end).apply();
            Store.at(this, end, Store.TIMER, Store.TIMER);
            draw();
        });
    }
}
