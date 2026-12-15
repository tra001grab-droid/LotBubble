package com.chetra.lotbubble;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class OverlayService extends Service {

    public static final String ACTION_STOP = "com.chetra.lotbubble.STOP";
    private static final String CHANNEL = "bubble";
    private static final int NOTIF_ID = 7;

    private static final String[] SYMS = {
            "EURUSD", "GBPUSD", "AUDUSD", "NZDUSD", "USDJPY", "USDCHF", "USDCAD", "XAUUSD"};
    private static final double[] RRS = {1, 1.5, 2, 3};

    private static final int RED = Color.parseColor("#E4002B");
    private static final int GREEN = Color.parseColor("#4CD486");
    private static final int BG = Color.parseColor("#F20E0E0E");
    private static final int FIELD = Color.parseColor("#1E1E1E");
    private static final int MUTED = Color.parseColor("#A0A0A0");

    private WindowManager wm;
    private TextView bubble;
    private View panel;
    private WindowManager.LayoutParams bp, pp;
    private boolean panelShown = false;

    private SharedPreferences prefs;
    private String sym = "EURUSD";
    private double rr = 2;
    private EditText eBal, eRisk, eEntry, eSl, eLev;
    private TextView tDir, tLot, tDetail;
    private LinearLayout symRow, rrRow;
    private String lastResult = "";
    private boolean loading = false;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        startAsForeground();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences("lot", MODE_PRIVATE);
        createBubble();
        createPanel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) {}
        try { if (panelShown) wm.removeView(panel); } catch (Exception ignored) {}
        super.onDestroy();
    }

    // ---------- foreground notification ----------
    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Lot Bubble", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        Intent stop = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        int piFlags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent stopPi = PendingIntent.getService(this, 0, stop, piFlags);
        Notification n = b.setContentTitle("Lot Bubble កំពុងដំណើរការ")
                .setContentText("ចុចដើម្បីបិទ bubble")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(stopPi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    // ---------- floating bubble ----------
    private void createBubble() {
        bubble = new TextView(this);
        bubble.setText("LOT");
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(13);
        bubble.setTypeface(null, Typeface.BOLD);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(RED);
        circle.setStroke(dp(2), Color.WHITE);
        bubble.setBackground(circle);

        bp = new WindowManager.LayoutParams(dp(56), dp(56), overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = prefs.getInt("bx", dp(8));
        bp.y = prefs.getInt("by", dp(220));

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy;
            float tx, ty;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = bp.x; sy = bp.y;
                        tx = e.getRawX(); ty = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - tx);
                        int dy = (int) (e.getRawY() - ty);
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                        bp.x = sx + dx;
                        bp.y = sy + dy;
                        wm.updateViewLayout(bubble, bp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            prefs.edit().putInt("bx", bp.x).putInt("by", bp.y).apply();
                        } else {
                            togglePanel();
                        }
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, bp);
    }

    private void togglePanel() {
        if (panelShown) {
            hideKeyboardAndRemovePanel();
        } else {
            wm.addView(panel, pp);
            panelShown = true;
        }
    }

    private void hideKeyboardAndRemovePanel() {
        try { wm.removeView(panel); } catch (Exception ignored) {}
        panelShown = false;
    }

    // ---------- calculator panel ----------
    private void createPanel() {
        Context c = this;
        ScrollView scroll = new ScrollView(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(14);
        box.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG);
        bg.setCornerRadius(dp(14));
        box.setBackground(bg);
        scroll.addView(box);

        // header
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("គណនា Lot · SL · TP", 17, Color.WHITE, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = text("✕", 20, Color.WHITE, true);
        close.setPadding(dp(14), dp(4), dp(6), dp(4));
        close.setOnClickListener(v -> hideKeyboardAndRemovePanel());
        head.addView(close);
        box.addView(head);

        // symbols
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        symRow = new LinearLayout(c);
        for (String s : SYMS) {
            TextView chip = chip(s.equals("XAUUSD") ? "XAUUSD មាស" : s);
            chip.setTag(s);
            chip.setOnClickListener(v -> {
                sym = (String) v.getTag();
                applyDefaults();
                markChips();
                calc();
            });
            symRow.addView(chip);
        }
        hs.addView(symRow);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(-1, -2);
        hsLp.topMargin = dp(10);
        box.addView(hs, hsLp);

        // inputs
        eBal = field();
        eRisk = field();
        eEntry = field();
        eSl = field();
        eLev = field();
        box.addView(row(labeled("លុយក្នុងគណនី $", eBal), labeled("ហានិភ័យ %", eRisk)));
        box.addView(row(labeled("តម្លៃចូល (Entry)", eEntry), labeled("Stop Loss", eSl)));

        // RR + leverage
        rrRow = new LinearLayout(c);
        for (double r : RRS) {
            TextView chip = chip("1:" + trim(r));
            chip.setTag(r);
            chip.setOnClickListener(v -> {
                rr = (Double) v.getTag();
                markChips();
                calc();
            });
            rrRow.addView(chip);
        }
        LinearLayout rrBox = new LinearLayout(c);
        rrBox.setOrientation(LinearLayout.VERTICAL);
        rrBox.addView(text("Risk : Reward", 12, MUTED, false));
        rrBox.addView(rrRow);
        box.addView(row(rrBox, labeled("Leverage 1:", eLev)));

        // results
        tDir = text("BUY", 14, Color.WHITE, true);
        tDir.setPadding(dp(10), dp(3), dp(10), dp(3));
        LinearLayout.LayoutParams dirLp = new LinearLayout.LayoutParams(-2, -2);
        dirLp.topMargin = dp(14);
        box.addView(tDir, dirLp);

        box.addView(text("ទំហំ Lot", 12, MUTED, false));
        tLot = text("0.00", 54, RED, true);
        box.addView(tLot);

        tDetail = text("", 14, Color.WHITE, false);
        tDetail.setLineSpacing(0, 1.25f);
        box.addView(tDetail);

        TextView copy = text("ចម្លងលទ្ធផល", 15, Color.BLACK, true);
        copy.setGravity(Gravity.CENTER);
        copy.setBackgroundColor(Color.WHITE);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("lot", lastResult));
            Toast.makeText(this, "បានចម្លង", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(-1, dp(46));
        cpLp.topMargin = dp(12);
        box.addView(copy, cpLp);

        TextView note = text("ឧបករណ៍សិក្សា មិនមែនជាដំបូន្មានវិនិយោគទេ", 11, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        box.addView(note);

        panel = scroll;

        // panel window: focusable so the keyboard works; touches outside go to MT5
        pp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        pp.gravity = Gravity.TOP;
        pp.y = dp(60);
        pp.horizontalMargin = 0.03f;
        pp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;

        // load saved values
        loading = true;
        sym = prefs.getString("sym", "EURUSD");
        rr = Double.longBitsToDouble(prefs.getLong("rr", Double.doubleToLongBits(2)));
        eBal.setText(prefs.getString("bal", "3000"));
        eRisk.setText(prefs.getString("risk", "1"));
        eEntry.setText(prefs.getString("entry", "1.07400"));
        eSl.setText(prefs.getString("sl", "1.07200"));
        eLev.setText(prefs.getString("lev", "100"));
        loading = false;

        TextWatcher w = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable s) { if (!loading) calc(); }
        };
        eBal.addTextChangedListener(w);
        eRisk.addTextChangedListener(w);
        eEntry.addTextChangedListener(w);
        eSl.addTextChangedListener(w);
        eLev.addTextChangedListener(w);

        markChips();
        calc();
    }

    private void applyDefaults() {
        double[] d;
        switch (sym) {
            case "GBPUSD": d = new double[]{1.2845, 1.2815}; break;
            case "AUDUSD": d = new double[]{0.6444, 0.6424}; break;
            case "NZDUSD": d = new double[]{0.5349, 0.5329}; break;
            case "USDJPY": d = new double[]{161.77, 161.47}; break;
            case "USDCHF": d = new double[]{0.8677, 0.8697}; break;
            case "USDCAD": d = new double[]{1.4432, 1.4402}; break;
            case "XAUUSD": d = new double[]{3698, 3688}; break;
            default: d = new double[]{1.07400, 1.07200};
        }
        loading = true;
        eEntry.setText(plain(d[0], digits()));
        eSl.setText(plain(d[1], digits()));
        loading = false;
    }

    // ---------- the maths ----------
    private int digits() { return sym.equals("XAUUSD") ? 2 : sym.endsWith("JPY") ? 3 : 5; }
    private double pipSize() { return sym.equals("XAUUSD") ? 0.1 : sym.endsWith("JPY") ? 0.01 : 0.0001; }

    /** money value of a 1.0 price move for 1 lot */
    private double unitValue(double price) {
        if (sym.equals("XAUUSD")) return 100;          // 100 oz
        if (sym.startsWith("USD")) return 100000 / price;
        return 100000;                                  // xxxUSD
    }

    private double margin(double lots, double price, double lev) {
        if (sym.equals("XAUUSD")) return lots * 100 * price / lev;
        if (sym.startsWith("USD")) return lots * 100000 / lev;
        return lots * 100000 * price / lev;
    }

    private void calc() {
        double bal = num(eBal), risk = num(eRisk), entry = num(eEntry), sl = num(eSl), lev = num(eLev);
        saveInputs();

        if (bal <= 0 || risk <= 0 || entry <= 0 || sl <= 0 || lev <= 0) {
            showError("បំពេញលេខឱ្យគ្រប់ និងធំជាង 0");
            return;
        }
        if (entry == sl) {
            showError("Stop Loss មិនអាចស្មើតម្លៃចូលបានទេ");
            return;
        }

        boolean buy = entry > sl;
        double dist = Math.abs(entry - sl);
        double lossPerLot = dist * unitValue(entry);
        double riskMoney = bal * risk / 100.0;
        double lots = Math.floor(riskMoney / lossPerLot * 100 + 1e-9) / 100.0;
        boolean tooSmall = lots < 0.01;
        if (tooSmall) lots = 0.01;

        double tp = buy ? entry + dist * rr : entry - dist * rr;
        double loss = lots * lossPerLot;
        double gain = loss * rr;
        double pips = dist / pipSize();
        double mar = margin(lots, entry, lev);
        int dg = digits();

        tDir.setText(buy ? "BUY" : "SELL");
        tDir.setBackgroundColor(buy ? GREEN : RED);
        tDir.setTextColor(buy ? Color.BLACK : Color.WHITE);
        tLot.setText(fmt(lots, 2));

        StringBuilder sb = new StringBuilder();
        sb.append("TP: ").append(plain(tp, dg)).append("\n");
        sb.append("ចម្ងាយ SL: ").append(fmt(pips, 1)).append(" pips\n");
        sb.append("ខាតបើប៉ះ SL: -$").append(fmt(loss, 2)).append("\n");
        sb.append("ចំណេញបើប៉ះ TP: +$").append(fmt(gain, 2)).append("\n");
        sb.append("Margin ត្រូវការ: $").append(fmt(mar, 2));
        if (tooSmall) sb.append("\n⚠ សូម្បី 0.01 lot ក៏ខាតលើស ").append(trim(risk)).append("% ដែរ");
        if (mar > bal * 0.5) sb.append("\n⚠ Margin ច្រើនជាងពាក់កណ្តាលគណនី");
        tDetail.setText(sb.toString());
        tDetail.setTextColor(tooSmall ? RED : Color.WHITE);

        lastResult = sym + " " + (buy ? "BUY" : "SELL") + " | Lot " + fmt(lots, 2)
                + " | Entry " + plain(entry, dg) + " | SL " + plain(sl, dg) + " | TP " + plain(tp, dg);
    }

    private void showError(String msg) {
        tLot.setText("—");
        tDetail.setText(msg);
        tDetail.setTextColor(RED);
    }

    private void saveInputs() {
        prefs.edit()
                .putString("sym", sym)
                .putLong("rr", Double.doubleToLongBits(rr))
                .putString("bal", eBal.getText().toString())
                .putString("risk", eRisk.getText().toString())
                .putString("entry", eEntry.getText().toString())
                .putString("sl", eSl.getText().toString())
                .putString("lev", eLev.getText().toString())
                .apply();
    }

    // ---------- small UI helpers ----------
    private void markChips() {
        for (int i = 0; i < symRow.getChildCount(); i++) {
            TextView t = (TextView) symRow.getChildAt(i);
            styleChip(t, sym.equals(t.getTag()));
        }
        for (int i = 0; i < rrRow.getChildCount(); i++) {
            TextView t = (TextView) rrRow.getChildAt(i);
            styleChip(t, ((Double) t.getTag()) == rr);
        }
    }

    private TextView chip(String label) {
        TextView t = text(label, 13, Color.WHITE, true);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private void styleChip(TextView t, boolean on) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(6));
        d.setColor(on ? Color.WHITE : Color.TRANSPARENT);
        d.setStroke(dp(1), Color.WHITE);
        t.setBackground(d);
        t.setTextColor(on ? Color.BLACK : Color.WHITE);
    }

    private EditText field() {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setTextColor(Color.WHITE);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        e.setBackgroundColor(FIELD);
        return e;
    }

    private LinearLayout labeled(String label, View v) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(text(label, 12, MUTED, false));
        l.addView(v, new LinearLayout.LayoutParams(-1, dp(44)));
        return l;
    }

    private LinearLayout row(View a, View b) {
        LinearLayout r = new LinearLayout(this);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, -2, 1);
        la.rightMargin = dp(8);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, -2, 1);
        r.addView(a, la);
        r.addView(b, lb);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(10);
        r.setLayoutParams(rp);
        return r;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private double num(EditText e) {
        try {
            return Double.parseDouble(e.getText().toString().trim().replace(',', '.'));
        } catch (Exception ex) {
            return 0;
        }
    }

    private static String fmt(double v, int d) {
        return String.format(Locale.US, "%,." + d + "f", v);
    }

    private static String plain(double v, int d) {
        return String.format(Locale.US, "%." + d + "f", v);
    }

    private static String trim(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
