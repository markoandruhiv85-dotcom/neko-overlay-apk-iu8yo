package com.neko.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class OverlayService extends Service {
    private WindowManager wm;
    private ImageView petView;
    private WindowManager.LayoutParams petParams;
    private LinearLayout cmdPanel;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int screenW = 1080;
    private int screenH = 1920;
    private int vx = 5;
    private boolean walking = true;
    private int tick = 0;

    private final Runnable walkLoop = new Runnable() {
        @Override
        public void run() {
            if (walking && petView != null && petParams != null) {
                petParams.x += vx;
                int maxX = Math.max(0, screenW - petParams.width);
                if (petParams.x <= 0) {
                    petParams.x = 0;
                    vx = Math.abs(vx);
                    petView.setScaleX(1f);
                } else if (petParams.x >= maxX) {
                    petParams.x = maxX;
                    vx = -Math.abs(vx);
                    petView.setScaleX(-1f);
                }
                tick++;
                if (tick % 12 == 0) {
                    petView.setImageResource((tick / 12) % 2 == 0 ? R.drawable.sprite_walk : R.drawable.sprite_idle);
                }
                try { wm.updateViewLayout(petView, petParams); } catch (Exception ignored) {}
            }
            handler.postDelayed(this, 33);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;

        int size = (int) (110 * dm.density);
        petView = new ImageView(this);
        petView.setImageResource(R.drawable.sprite_idle);

        petParams = new WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        petParams.gravity = Gravity.TOP | Gravity.START;
        petParams.x = screenW / 3;
        petParams.y = screenH - size - 160;

        petView.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = petParams.x;
                        startY = petParams.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - touchX;
                        float dy = e.getRawY() - touchY;
                        if (Math.abs(dx) > 12 || Math.abs(dy) > 12) moved = true;
                        petParams.x = startX + (int) dx;
                        petParams.y = startY + (int) dy;
                        wm.updateViewLayout(petView, petParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) toggleCommandPanel();
                        return true;
                }
                return false;
            }
        });

        wm.addView(petView, petParams);
        handler.post(walkLoop);
    }

    private void toggleCommandPanel() {
        if (cmdPanel != null) {
            try { wm.removeView(cmdPanel); } catch (Exception ignored) {}
            cmdPanel = null;
            return;
        }
        cmdPanel = new LinearLayout(this);
        cmdPanel.setOrientation(LinearLayout.VERTICAL);
        cmdPanel.setPadding(36, 36, 36, 36);
        cmdPanel.setBackgroundColor(Color.parseColor("#EE121826"));

        TextView reply = new TextView(this);
        reply.setText("Мяу! Введи команду: время, стой, гуляй, wifi, настройки, скрыть");
        reply.setTextColor(Color.WHITE);
        reply.setTextSize(14);
        reply.setPadding(0, 0, 0, 20);
        cmdPanel.addView(reply);

        EditText input = new EditText(this);
        input.setHint("Команда...");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        cmdPanel.addView(input);

        Button runBtn = new Button(this);
        runBtn.setText("Выполнить");
        runBtn.setOnClickListener(v -> {
            String cmd = input.getText().toString().trim().toLowerCase(Locale.ROOT);
            input.setText("");
            if (cmd.contains("стой") || cmd.contains("стоп")) {
                walking = false;
                petView.setImageResource(R.drawable.sprite_idle);
                reply.setText("Остановилась!");
            } else if (cmd.contains("гуляй") || cmd.contains("иди")) {
                walking = true;
                reply.setText("Иду гулять по экрану!");
            } else if (cmd.contains("время")) {
                String t = new SimpleDateFormat("HH:mm:ss dd.MM.yyyy", Locale.getDefault()).format(new Date());
                reply.setText("Сейчас: " + t);
            } else if (cmd.contains("wifi") || cmd.contains("вайфай")) {
                Intent i = new Intent(Settings.ACTION_WIFI_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                toggleCommandPanel();
            } else if (cmd.contains("настрой")) {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                toggleCommandPanel();
            } else if (cmd.contains("скрыть") || cmd.contains("убрать")) {
                stopSelf();
            } else {
                reply.setText("Команда: " + cmd + " (доступно: стой, гуляй, время, wifi, настройки, скрыть)");
            }
        });
        cmdPanel.addView(runBtn);

        Button closeBtn = new Button(this);
        closeBtn.setText("Закрыть");
        closeBtn.setOnClickListener(v -> toggleCommandPanel());
        cmdPanel.addView(closeBtn);

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                (int) (screenW * 0.85),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        p.gravity = Gravity.CENTER;
        wm.addView(cmdPanel, p);
    }

    private void startForegroundNotification() {
        String chId = "neko_overlay_ch";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(chId, "Neko Overlay", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, chId)
                : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Neko Companion")
                .setContentText("Персонаж активен поверх экрана")
                .setSmallIcon(R.drawable.sprite_idle)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(walkLoop);
        if (petView != null) try { wm.removeView(petView); } catch (Exception ignored) {}
        if (cmdPanel != null) try { wm.removeView(cmdPanel); } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
