package app.klodik;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Плитка в шторке: «домой / гулять» (на телефоне вместо клавиши Pause). */
public class KlodikTile extends TileService {
    @Override
    public void onStartListening() { refresh(); }

    void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean run = PetService.running();
        boolean home = run && PetService.instance.pet != null && PetService.instance.pet.isHome();
        t.setState(run && !home ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Клодик");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(!run ? "выключен" : (home ? "дома" : "гуляет"));
        t.updateTile();
    }

    @Override
    public void onClick() {
        if (!Settings.canDrawOverlays(this)) { openApp(); return; }
        try {
            PetService.send(this, PetService.running() ? "home" : null);
        } catch (Exception e) {
            openApp();
        }
        refresh();
    }

    @SuppressWarnings("deprecation")
    void openApp() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
