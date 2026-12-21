package com.nelson.timerpantalla;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Burbuja flotante encima de todas las apps, y pantalla de "se acabó" cuando no queda tiempo. */
public class BubbleService extends Service {
    public static volatile boolean running = false;
    static final String CH = "burbuja";

    WindowManager wm;
    TimerView bubble;
    WindowManager.LayoutParams bp;
    LinearLayout full;
    TimerView fullTimer;
    LinearLayout gate;
    TextView gateQ;
    EditText gateA;
    int answer;
    long snoozeUntil = 0;
    final Handler h = new Handler(Looper.getMainLooper());
    int tick = 0;
    final Set<Integer> warned = new HashSet<>();
    String warnDay = "";
    ToneGenerator tone;

    @Override public IBinder onBind(Intent i) { return null; }

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    public void onCreate() {
        super.onCreate();
        Store.load(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Burbuja del timer", NotificationManager.IMPORTANCE_MIN));
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Mi tiempo")
                .setContentText("La burbuja del timer está activa")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);

        try { tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90); } catch (Exception ignored) {}
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        addBubble();
        buildFull();
        running = true;
        h.post(loop);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) { return START_STICKY; }

    void addBubble() {
        bubble = new TimerView(this);
        bp = new WindowManager.LayoutParams(dp(96), dp(96),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = Store.prefs(this).getInt("bx", dp(8));
        bp.y = Store.prefs(this).getInt("by", dp(120));
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = bp.x; oy = bp.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) + Math.abs(dy) > dp(8)) moved = true;
                        bp.x = ox + (int) dx; bp.y = oy + (int) dy;
                        wm.updateViewLayout(bubble, bp); return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) Store.prefs(BubbleService.this).edit().putInt("bx", bp.x).putInt("by", bp.y).apply();
                        else startActivity(new Intent(BubbleService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, bp);
    }

    void buildFull() {
        full = new LinearLayout(this);
        full.setOrientation(LinearLayout.VERTICAL);
        full.setGravity(Gravity.CENTER);
        full.setBackgroundColor(0xFF2B2160);
        full.setPadding(dp(24), dp(24), dp(24), dp(24));

        TextView moon = new TextView(this);
        moon.setText("🌙");
        moon.setTextSize(64);
        moon.setGravity(Gravity.CENTER);
        full.addView(moon);

        fullTimer = new TimerView(this);
        full.addView(fullTimer, new LinearLayout.LayoutParams(dp(260), dp(260)));

        Button adults = new Button(this);
        adults.setText("Adultos");
        adults.setAllCaps(false);
        adults.setAlpha(0.6f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(40);
        full.addView(adults, lp);

        gate = new LinearLayout(this);
        gate.setOrientation(LinearLayout.VERTICAL);
        gate.setGravity(Gravity.CENTER_HORIZONTAL);
        gate.setVisibility(View.GONE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE); bg.setCornerRadius(dp(20));
        gate.setBackground(bg);
        gate.setPadding(dp(20), dp(16), dp(20), dp(16));
        gateQ = new TextView(this);
        gateQ.setTextSize(22); gateQ.setTextColor(TimerView.INK);
        gate.addView(gateQ);
        gateA = new EditText(this);
        gateA.setInputType(InputType.TYPE_CLASS_NUMBER);
        gateA.setTextSize(22); gateA.setTextColor(TimerView.INK);
        gate.addView(gateA, new LinearLayout.LayoutParams(dp(160), LinearLayout.LayoutParams.WRAP_CONTENT));
        Button ok = new Button(this);
        ok.setText("15 minutos más");
        ok.setAllCaps(false);
        gate.addView(ok);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gl.topMargin = dp(16);
        full.addView(gate, gl);

        adults.setOnClickListener(v -> {
            Random rnd = new Random();
            int a = 6 + rnd.nextInt(7), b = 12 + rnd.nextInt(8);
            answer = a * b;
            gateQ.setText("¿Cuánto es " + a + " × " + b + "?");
            gateA.setText("");
            gate.setVisibility(View.VISIBLE);
            gateA.requestFocus();
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            im.showSoftInput(gateA, InputMethodManager.SHOW_IMPLICIT);
        });
        ok.setOnClickListener(v -> {
            String t = gateA.getText().toString().trim();
            if (t.equals(String.valueOf(answer))) {
                snoozeUntil = System.currentTimeMillis() + 15 * 60000L;
                gate.setVisibility(View.GONE);
                hideFull();
            } else {
                gateA.setText("");
                gateA.setHint("Intenta otra vez");
            }
        });
    }

    boolean fullShown = false;

    void showFull() {
        if (fullShown) return;
        WindowManager.LayoutParams fp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        fp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
        try { wm.addView(full, fp); fullShown = true; } catch (Exception ignored) {}
        beep(4);
    }

    void hideFull() {
        if (!fullShown) return;
        try { wm.removeView(full); } catch (Exception ignored) {}
        fullShown = false;
        gate.setVisibility(View.GONE);
    }

    void beep(int n) {
        if (tone == null) return;
        for (int i = 0; i < n; i++) h.postDelayed(() -> tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 250), i * 400L);
    }

    void wiggle() {
        bubble.animate().rotation(-15).setDuration(120).withEndAction(() ->
                bubble.animate().rotation(15).setDuration(240).withEndAction(() ->
                        bubble.animate().rotation(0).setDuration(120).start()).start()).start();
    }

    final Runnable loop = new Runnable() {
        @Override public void run() {
            if (tick % 10 == 0) Store.fetch(BubbleService.this, null);
            tick++;
            long left = Store.leftMs();
            String today = Store.today();
            if (!today.equals(warnDay)) { warnDay = today; warned.clear(); }
            if (left <= 0) {
                if (Store.running()) Store.finish(BubbleService.this);
                if (System.currentTimeMillis() > snoozeUntil) showFull();
            } else {
                hideFull();
                snoozeUntil = 0;
                for (int w : new int[]{15, 5, 1}) {
                    if (Store.running() && left <= w * 60000L && !warned.contains(w)) {
                        warned.add(w);
                        beep(w == 1 ? 3 : 2);
                        wiggle();
                    }
                }
                if (left > 15 * 60000L) warned.clear();
            }
            bubble.invalidate();
            if (fullShown) fullTimer.invalidate();
            h.postDelayed(this, 1000);
        }
    };

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacksAndMessages(null);
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) {}
        hideFull();
        if (tone != null) tone.release();
        super.onDestroy();
    }
}
