package app.klodik;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Экран настроек: выпустить/убрать Клодика, размер, переключатели, занятия по кнопке. */
public class MainActivity extends Activity {
    static final int BG = 0xFF1C1A19, CARD = 0xFF2A2624, CREAM = 0xFFF3E6D3, DIM = 0xFFB9AC9C;

    Prefs prefs;
    LinearLayout root;
    float d;
    Button bRun, bHome, bPerm;
    TextView tPerm, tSize;
    LinearLayout permCard;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        d = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFitsSystemWindows(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        sv.addView(root);
        setContentView(sv);

        Preview pv = new Preview(this);
        root.addView(pv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));

        TextView title = text("Клодик", 30, CREAM);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = text("пиксельный краб, который живёт поверх экрана", 14, DIM);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, dp(16));
        root.addView(sub);

        permCard = card();
        tPerm = text("Чтобы Клодик гулял поверх других приложений, разреши ему «Показ поверх других приложений».", 14, CREAM);
        permCard.addView(tPerm);
        bPerm = button("Открыть разрешение", true);
        bPerm.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        permCard.addView(bPerm, lpTop(10));
        root.addView(permCard, lpTop(0));

        bRun = button("Выпустить Клодика", true);
        bRun.setTextSize(18);
        bRun.setOnClickListener(v -> toggleRun());
        root.addView(bRun, lpTop(12));
        bHome = button("Домой", false);
        bHome.setOnClickListener(v -> { PetService.send(this, "home"); root.postDelayed(this::refresh, 300); });
        root.addView(bHome, lpTop(8));

        // занятия
        root.addView(header("Занятия"));
        GridLayout g = new GridLayout(this);
        g.setColumnCount(2);
        String[][] acts = {
                {"💻 Ноутбук", "laptop"}, {"☕ Кофе", "coffee"}, {"🐞 Поймать баг", "hunt"}, {"💪 Зарядка", "exercise"},
                {"👀 Ку-ку", "peek"}, {"🎵 Танец", "dance"}, {"💭 Подумать", "think"}, {"🪑 Посидеть сверху", "sit"},
                {"📝 Записка", "note"}, {"🖼 Картина", "picture"}, {"📣 Позвать", "summon"}, {"🧹 Убрать записки", "clear"},
        };
        for (String[] a : acts) {
            Button bt = button(a[0], false);
            bt.setTextSize(14);
            final String cmd = a[1];
            bt.setOnClickListener(v -> {
                if (!Settings.canDrawOverlays(this)) { refresh(); return; }
                PetService.send(this, cmd);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            g.addView(bt, lp);
        }
        root.addView(g);

        // размер
        root.addView(header("Размер"));
        LinearLayout sc = card();
        tSize = text("", 15, CREAM);
        sc.addView(tSize);
        SeekBar sb = new SeekBar(this);
        sb.setMax(8);
        sb.setProgress(prefs.size() - 1);
        sb.setProgressTintList(ColorStateList.valueOf(Sprite.BODY));
        sb.setThumbTintList(ColorStateList.valueOf(Sprite.BODY));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                prefs.size(p + 1);
                updateSizeLabel();
                pv.invalidate();
                if (user && PetService.running()) startService(new Intent(MainActivity.this, PetService.class).putExtra("cmd", "size").putExtra("v", p + 1));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        sc.addView(sb, lpTop(8));
        root.addView(sc);
        updateSizeLabel();

        // переключатели
        root.addView(header("Характер"));
        LinearLayout sw = card();
        sw.addView(toggle("Звуки", "sounds", false));
        sw.addView(toggle("Болтать сам по себе", "chatter", true));
        sw.addView(toggle("Приносить записки", "notes", true));
        sw.addView(toggle("Рисовать картины", "pictures", true));
        sw.addView(toggle("Печатать вместе со мной", "typeAlong", true));
        sw.addView(toggle("Напоминать про перерыв", "breaks", true));
        root.addView(sw);

        root.addView(header("Как играть"));
        LinearLayout help = card();
        help.addView(text(
                "• Тапни Клодика — подпрыгнет и что-нибудь скажет.\n" +
                "• Потри пальцем туда-сюда — замурлычет.\n" +
                "• Потяни — можно носить его по экрану.\n" +
                "• Долгое нажатие — откроется этот экран.\n" +
                "• Когда ты много печатаешь, он достаёт ноутбук и стучит в такт.\n" +
                "• Плитка «Клодик» в шторке быстрых настроек — домой и гулять (как Pause на компьютере). Добавь её через карандаш в шторке.\n" +
                "• Тап по домику — тоже выйти погулять. Тап по жучку — поймать баг самому.", 14, CREAM));
        root.addView(help);

        TextView foot = text("Фанатский проект, сделан вместе с Claude. Не связан с Anthropic.", 12, DIM);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(20), 0, 0);
        root.addView(foot);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        root.postDelayed(this::refresh, 600);
    }

    void toggleRun() {
        if (!Settings.canDrawOverlays(this)) { refresh(); return; }
        if (PetService.running()) PetService.send(this, "stop");
        else PetService.send(this, null);
        root.postDelayed(this::refresh, 400);
    }

    void refresh() {
        boolean perm = Settings.canDrawOverlays(this);
        permCard.setVisibility(perm ? View.GONE : View.VISIBLE);
        boolean run = PetService.running();
        bRun.setText(run ? "Убрать Клодика" : "Выпустить Клодика");
        bRun.setEnabled(perm);
        bRun.setAlpha(perm ? 1f : 0.5f);
        boolean home = run && PetService.instance.pet != null && PetService.instance.pet.isHome();
        bHome.setText(home ? "🏠 Выйти погулять" : "🏠 Отправить домой");
        bHome.setVisibility(run ? View.VISIBLE : View.GONE);
    }

    void updateSizeLabel() {
        String[] names = {"Крошка", "Малыш", "Обычный", "Побольше", "Крупный", "Большой", "Огромный", "Великан", "Гигант"};
        tSize.setText("Размер: " + names[Math.max(0, Math.min(8, prefs.size() - 1))]);
    }

    // ───────── маленькие помощники для интерфейса ─────────
    int dp(float v) { return Math.round(v * d); }

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    TextView header(String s) {
        TextView t = text(s, 13, Sprite.BODY);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(4), dp(22), 0, dp(8));
        return t;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        return c;
    }

    Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(primary ? Color.WHITE : CREAM);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? Sprite.BODY : CARD);
        bg.setCornerRadius(dp(14));
        b.setBackground(bg);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setStateListAnimator(null);
        return b;
    }

    LinearLayout.LayoutParams lpTop(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(top);
        return lp;
    }

    @SuppressWarnings("deprecation")
    Switch toggle(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setTextColor(CREAM);
        s.setChecked(prefs.get(key, def));
        s.setPadding(0, dp(8), 0, dp(8));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{Sprite.BODY, 0xFF8A817A}));
        s.setTrackTintList(new ColorStateList(states, new int[]{0xFF8C4F3B, 0xFF4A4542}));
        s.setOnCheckedChangeListener((v, on) -> {
            prefs.set(key, on);
            if (PetService.running()) startService(new Intent(this, PetService.class).putExtra("cmd", "prefs"));
        });
        return s;
    }

    /** Живая картинка Клодика вверху экрана. */
    final class Preview extends View {
        long start = System.nanoTime();

        Preview(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas c) {
            float t = (System.nanoTime() - start) / 1e9f;
            int P = Math.max(2, Math.round(getHeight() / 22f));
            Pose p = new Pose();
            p.glint = true;
            float cyc = t % 8f;
            if (cyc < 3.2f) {
                float ph = t * 3.2f;
                for (int i = 0; i < 4; i++) {
                    float q = ph / 2f + ((i == 0 || i == 2) ? 0 : 0.5f);
                    q -= (float) Math.floor(q);
                    p.footY[i] = q < 0.5f ? 0 : -(float) Math.sin((q - 0.5f) * 2 * Math.PI) * 2f;
                }
                p.bob = Math.abs(Math.sin(ph * Math.PI)) > 0.6 ? -1 : 0;
                float sw = (float) Math.sin(ph * Math.PI) * 14;
                p.armAngL = 142 + sw; p.armAngR = 142 - sw;
            } else if (cyc < 5f) {
                p.armAngL = 142;
                p.armAngR = 255 + 22 * (float) Math.sin(t * 15);
                p.armLenR = 7;
            } else {
                p.armAngL = p.armAngR = 142 + (float) Math.sin(t * 1.3) * 3;
                if (cyc > 6.5f) { p.happy = true; p.blush = true; }
            }
            if ((t % 4.1f) < 0.15f) p.eyeOpen = 1;
            int ox = getWidth() / 2 - 14 * P, oy = getHeight() - 18 * P;
            c.drawOval(getWidth() / 2f - 12 * P, oy + 16 * P - 2 * P, getWidth() / 2f + 12 * P, oy + 16 * P + 2 * P, Sprite.paint(0x48000000));
            Sprite.draw(c, ox, oy, P, p);
            postInvalidateOnAnimation();
        }
    }
}
