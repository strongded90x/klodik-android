package app.klodik;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.service.quicksettings.TileService;
import android.view.Choreographer;
import android.view.WindowManager;

/** Фоновый сервис: держит Клодика на экране, кадры идут в такт дисплею (Choreographer). */
public class PetService extends Service implements Choreographer.FrameCallback, Pet.Host {
    static final String CHANNEL = "klodik";
    static final int NID = 1;
    static PetService instance;

    Pet pet;
    Prefs prefs;
    long lastNanos;
    boolean frameScheduled, screenOn = true, lastHome;
    BroadcastReceiver screenRx;

    static boolean running() { return instance != null; }

    static void send(Context ctx, String cmd) {
        Intent i = new Intent(ctx, PetService.class).putExtra("cmd", cmd);
        if (running()) ctx.startService(i);
        else ctx.startForegroundService(i);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = new Prefs(this);
        Sfx.on = prefs.sounds();
        Sfx.init();
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Клодик на экране", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Пока Клодик гуляет, здесь висит его уведомление с кнопками");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        if (Build.VERSION.SDK_INT >= 34) startForeground(NID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(NID, buildNotification());
        pet = new Pet(this, getSystemService(WindowManager.class), prefs, this);
        PowerManager pm = getSystemService(PowerManager.class);
        screenOn = pm == null || pm.isInteractive();
        screenRx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(a)) { screenOn = false; }
                else if (Intent.ACTION_SCREEN_ON.equals(a) || Intent.ACTION_USER_PRESENT.equals(a)) {
                    if (!screenOn) { screenOn = true; pet.onScreenOn(); }
                    kick();
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenRx, f);
        kick();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String cmd = intent != null ? intent.getStringExtra("cmd") : null;
        if ("stop".equals(cmd)) { stopSelf(); return START_NOT_STICKY; }
        if ("prefs".equals(cmd)) {
            Sfx.on = prefs.sounds();
        } else if ("size".equals(cmd)) {
            pet.setSize(intent.getIntExtra("v", prefs.size()));
        } else if (cmd != null) {
            pet.command(cmd);
        }
        kick();
        stateChanged();
        return START_STICKY;
    }

    void kick() {
        if (frameScheduled || !screenOn) return;
        lastNanos = System.nanoTime();
        frameScheduled = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long nanos) {
        frameScheduled = false;
        if (instance != this) return;
        float dt = Math.min(0.05f, Math.max(0f, (nanos - lastNanos) / 1e9f));
        lastNanos = nanos;
        try {
            pet.update(dt);
            pet.render();
        } catch (Exception ignored) {
        }
        if (screenOn && pet.needsFrames()) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override
    public void stateChanged() {
        boolean home = pet != null && pet.isHome();
        if (home != lastHome || pet == null) {
            lastHome = home;
            getSystemService(NotificationManager.class).notify(NID, buildNotification());
            try { TileService.requestListeningState(this, new ComponentName(this, KlodikTile.class)); } catch (Exception ignored) { }
        }
    }

    @Override
    public void openSettings() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception ignored) { }
    }

    private PendingIntent cmdIntent(String cmd, int req) {
        return PendingIntent.getService(this, req, new Intent(this, PetService.class).putExtra("cmd", cmd),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildNotification() {
        boolean home = pet != null && pet.isHome();
        Icon icon = Icon.createWithResource(this, R.drawable.ic_stat);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(home ? "Клодик дома" : "Клодик гуляет")
                .setContentText(home ? "Нажми «Гулять», чтобы он вышел" : "Тапни, погладь или перетащи его пальцем")
                .setContentIntent(open)
                .setOngoing(true)
                .setColor(Sprite.BODY)
                .addAction(new Notification.Action.Builder(icon, home ? "Гулять" : "Домой", cmdIntent("home", 1)).build())
                .addAction(new Notification.Action.Builder(icon, "Позвать", cmdIntent("summon", 2)).build())
                .addAction(new Notification.Action.Builder(icon, "Выключить", cmdIntent("stop", 3)).build())
                .build();
    }

    @Override
    public void onDestroy() {
        instance = null;
        try { unregisterReceiver(screenRx); } catch (Exception ignored) { }
        if (pet != null) pet.destroy();
        Sfx.release();
        try { TileService.requestListeningState(this, new ComponentName(this, KlodikTile.class)); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
