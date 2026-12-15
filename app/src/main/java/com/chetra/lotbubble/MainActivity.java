package com.chetra.lotbubble;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    static final String MT5_PACKAGE = "net.metaquotes.metatrader5";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);
        root.setBackgroundColor(Color.parseColor("#0E0E0E"));

        TextView title = new TextView(this);
        title.setText("Lot Bubble");
        title.setTextColor(Color.WHITE);
        title.setTextSize(32);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("ប៊ូតុងអណ្តែតពណ៌ក្រហមនឹងលោតពីលើ MetaTrader 5។\n"
                + "ចុចលើវា ដើម្បីគណនា Lot · SL · TP តាម % ហានិភ័យ។\n"
                + "អូសវា ដើម្បីប្តូរទីតាំង។");
        info.setTextColor(Color.parseColor("#BBBBBB"));
        info.setTextSize(16);
        info.setPadding(0, dp(12), 0, dp(28));
        root.addView(info);

        Button start = makeButton("បើក Bubble + MT5", "#E4002B");
        start.setOnClickListener(v -> startBubble());
        root.addView(start);

        Button stop = makeButton("បិទ Bubble", "#333333");
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, OverlayService.class);
            i.setAction(OverlayService.ACTION_STOP);
            startService(i);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(12);
        root.addView(stop, lp);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private void startBubble() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "សូមបើក \"Display over other apps\" ឱ្យ Lot Bubble", Toast.LENGTH_LONG).show();
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
            return;
        }

        Intent svc = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);

        Intent mt5 = getPackageManager().getLaunchIntentForPackage(MT5_PACKAGE);
        if (mt5 != null) {
            startActivity(mt5);
        } else {
            Toast.makeText(this, "រកមិនឃើញ MetaTrader 5 ក្នុងទូរស័ព្ទ", Toast.LENGTH_LONG).show();
        }
    }

    private Button makeButton(String text, String color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setBackgroundColor(Color.parseColor(color));
        b.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
