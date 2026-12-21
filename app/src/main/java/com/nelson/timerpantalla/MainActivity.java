package com.nelson.timerpantalla;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Random;

public class MainActivity extends Activity {
    BarView timer;
    Button go;
    TextView title, status, stars;
    final Handler h = new Handler(Looper.getMainLooper());
    int tick = 0;

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Store.load(this);
        getWindow().setStatusBarColor(0xFF3AA8F0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(0xFF3AA8F0);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        title = new TextView(this);
        title.setTextColor(Color.WHITE); title.setTextSize(26); title.setTypeface(null, android.graphics.Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button adults = new Button(this);
        adults.setText("Adultos"); adults.setAllCaps(false);
        adults.setOnClickListener(v -> askGate(this::adultMenu));
        top.addView(adults);
        root.addView(top, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        android.view.View sp1 = new android.view.View(this);
        root.addView(sp1, new LinearLayout.LayoutParams(1, 0, 1));
        timer = new BarView(this);
        root.addView(timer, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(110)));

        stars = new TextView(this);
        stars.setTextSize(40); stars.setGravity(Gravity.CENTER);
        root.addView(stars);

        go = new Button(this);
        go.setTextSize(44); go.setTextColor(TimerView.INK);
        GradientDrawable gb = new GradientDrawable();
        gb.setShape(GradientDrawable.OVAL); gb.setColor(Color.WHITE);
        go.setBackground(gb);
        go.setOnClickListener(v -> {
            if (Store.running()) askGate(() -> { if (Store.running()) Store.toggle(this); refresh(); });
            else { Store.toggle(this); refresh(); }
        });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(130), dp(130));
        gl.topMargin = dp(12);
        root.addView(go, gl);
        android.view.View sp2 = new android.view.View(this);
        root.addView(sp2, new LinearLayout.LayoutParams(1, 0, 1));

        status = new TextView(this);
        status.setTextColor(Color.WHITE); status.setTextSize(14); status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(12), 0, 0);
        root.addView(status);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        startBubbleIfReady(this);
        Store.fetch(this, () -> h.post(this::refresh));
        h.post(loop);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(loop);
    }

    final Runnable loop = new Runnable() {
        @Override public void run() {
            if (++tick % 5 == 0) Store.fetch(MainActivity.this, null);
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    void refresh() {
        long left = Store.leftMs(), lim = Store.limitMs();
        boolean done = left <= 0;
        title.setText(Store.name == null || Store.name.isEmpty() ? "Mi tiempo de pantalla" : "Tiempo de " + Store.name);
        float f = Math.max(0f, left / (float) lim);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(f > i / 5f + 1e-6 ? "★" : "☆");
        stars.setText(sb.toString());
        stars.setTextColor(0xFFFFD23F);
        go.setText(done ? "🌙" : Store.running() ? "⏸" : "▶");
        go.setAlpha(Store.running() ? 0.55f : 1f);
        go.setEnabled(!done);
        String st;
        if (!Store.configured()) st = "Sin conectar a la familia — toca Adultos";
        else if (Store.error != null) st = Store.error;
        else if (Store.synced) st = "✓ Sincronizado con la familia";
        else st = "Conectando…";
        st += "\nQuedan " + (long) Math.ceil(Math.max(0, left) / 60000.0) + " min de " + lim / 60000 + " min";
        if (!Settings.canDrawOverlays(this)) st += "\nFalta el permiso de la burbuja — toca Adultos";
        status.setText(st);
        timer.invalidate();
    }

    static void startBubbleIfReady(Context c) {
        if (Settings.canDrawOverlays(c) && !BubbleService.running && !Store.prefs(c).getBoolean("off", false)) {
            c.startForegroundService(new Intent(c, BubbleService.class));
        }
    }

    void askGate(Runnable onOk) {
        Random rnd = new Random();
        int a = 6 + rnd.nextInt(7), b = 12 + rnd.nextInt(8);
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this)
                .setTitle("Solo adultos")
                .setMessage("¿Cuánto es " + a + " × " + b + "?")
                .setView(in)
                .setPositiveButton("Entrar", (d, w) -> {
                    if (in.getText().toString().trim().equals(String.valueOf(a * b))) onOk.run();
                    else Toast.makeText(this, "Respuesta incorrecta", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    void adultMenu() {
        String[] items = {
                "Conectar a la familia (pegar enlace especial)",
                "Dar permiso para la burbuja",
                "Encender la burbuja",
                "Apagar la burbuja"
        };
        new AlertDialog.Builder(this)
                .setTitle("Adultos")
                .setItems(items, (d, w) -> {
                    if (w == 0) askLink();
                    else if (w == 1) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                    else if (w == 2) {
                        Store.prefs(this).edit().putBoolean("off", false).apply();
                        if (!Settings.canDrawOverlays(this)) Toast.makeText(this, "Primero da el permiso para la burbuja", Toast.LENGTH_LONG).show();
                        else startBubbleIfReady(this);
                    } else {
                        Store.prefs(this).edit().putBoolean("off", true).apply();
                        stopService(new Intent(this, BubbleService.class));
                    }
                })
                .show();
    }

    void askLink() {
        EditText in = new EditText(this);
        in.setHint("https://…#f=…");
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData cd = cm.getPrimaryClip();
        if (cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null) {
            String t = cd.getItemAt(0).getText().toString();
            if (t.contains("#f=")) in.setText(t);
        }
        new AlertDialog.Builder(this)
                .setTitle("Pega el enlace especial")
                .setMessage("Es el enlace que copiaste en el timer web: Adultos → Sincronizar familia → Copiar enlace.")
                .setView(in)
                .setPositiveButton("Conectar", (d, w) -> {
                    if (Store.setLink(this, in.getText().toString())) {
                        Toast.makeText(this, "¡Conectado!", Toast.LENGTH_SHORT).show();
                        Store.fetch(this, () -> h.post(this::refresh));
                    } else {
                        Toast.makeText(this, "Ese enlace no sirve. Copia el enlace especial completo.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
