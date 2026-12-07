package app.klodik;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Сам Клодик: поведение, физика, отрисовка. Логика перенесена из версии для Windows. */
final class Pet {
    interface Host {
        void stateChanged();
        void openSettings();
    }

    enum Mode { ENTER, IDLE, WALK, THINK, FETCH_GO, FETCH_PULL, SIT_GO, SIT, FALL, SLEEP, DRAGGED, DANCE, LAPTOP, GO_HOME, HOME, LEAVE_HOME, COFFEE, HUNT, EXERCISE, PEEK }
    enum Lap { PULL, OPEN, TYPE, DONE, CLOSE, STOW }

    static final class Particle { float x, y, vx, vy, life, max, grav; int kind, var; }
    static final class Bubble { String text; float shown, hold; boolean think; }

    static final int MAX_NOTES = 3;

    final Context ctx;
    final WindowManager wm;
    final Prefs prefs;
    final Host host;
    final Random rnd = new Random();
    final float D;

    int P, U;
    float S, walkSpd, runSpd;
    final Rect screen = new Rect(), area = new Rect();
    float areaT;

    float px, py;
    Mode mode = Mode.ENTER;
    float T, modeT, modeDur, pauseLeft;
    float tx, ty, walkSpeed;
    String sayOnArrive;
    float walkPhase; boolean moving;
    int eyeDX, eyeDY; float lookT;
    float blinkT, nextBlink = 3f;
    float lift, liftV, squashT;
    boolean armsUp;
    Bubble bubble; final RectF bubbleRect = new RectF(); List<String> bubbleLines = new ArrayList<>();
    String thinkVerb; float thinkVerbT;
    final List<Particle> parts = new ArrayList<>();
    float vx, vy, curSpeed, dirXRaw, moveAmt, moveDirX;
    float eyeFX, eyeFY, armFL, armFR, waveT;
    float happyT, sitT, sitOffX, fallVY, fallTo, zT, danceJumpT;
    float lastActivity, breakAcc;
    final List<Float> clicks = new ArrayList<>();
    final List<Float> taps = new ArrayList<>();
    float lastUserTap = -99;
    int lastChimeHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
    int artNo;

    // записки
    final List<NoteWin> notes = new ArrayList<>();
    NoteWin pullNote, pendingNote; int pullSide; float pullY;

    // ноутбук
    Lap lap; float lapT, lapLid, lapRise, lapPause, lapTapT, tapShowT; int tapSide, lapLine; float lapChars;
    final List<String> lapLines = new ArrayList<>();
    final StringBuilder lapTyped = new StringBuilder();
    boolean lapShown; final RectF termRect = new RectF(); String termLongest = "";

    // кофе, зарядка, баг, ку-ку
    boolean coffeeShown; float coffeeSip; int stage; float stageT;
    float bugX, bugY, bugVX, bugVY, bugTurnT; boolean bugShown;
    int peekSide; float peekEdge;

    // домик
    boolean houseShown, inside, houseLit; float houseRise = 1, houseDoor, houseT; int houseX, houseY = -1;

    // касания
    boolean pressed, dragging, longFired; float downX, downY, downT, lastTX, pathLen, dragOffX, dragOffY; int reversals, lastSign;

    // окна
    final FloatWin crabWin, bugWin, houseWin;

    // краски
    final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG), pMono = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint pWhite = Sprite.paint(0xFFFFFFFF), pInk = Sprite.paint(NoteWin.INK), pTerm = Sprite.paint(0xFF1E1A18),
            pTermText = new Paint(Paint.ANTI_ALIAS_FLAG), pShadow = Sprite.paint(0x48000000),
            pHeart = Sprite.paint(0xFFE85A86), pZ = Sprite.paint(0xFF8597C9), pDust = Sprite.paint(0xFFA89F96),
            pSteam = Sprite.paint(0xFFD8D2CA), pBug = Sprite.paint(0xFF5DAA45), pTermPrompt = new Paint(Paint.ANTI_ALIAS_FLAG);

    Pet(Context ctx, WindowManager wm, Prefs prefs, Host host) {
        this.ctx = ctx; this.wm = wm; this.prefs = prefs; this.host = host;
        D = ctx.getResources().getDisplayMetrics().density;
        pTermText.setColor(0xFFF3E6D3);
        pTermText.setTypeface(Typeface.MONOSPACE);
        pTermPrompt.setColor(Sprite.BODY);
        pTermPrompt.setTypeface(Typeface.MONOSPACE);
        pText.setColor(NoteWin.INK);
        pText.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        applyScale();
        crabWin = new FloatWin(ctx, wm, true);
        crabWin.painter = this::drawCrab;
        crabWin.toucher = this::onCrabTouch;
        bugWin = new FloatWin(ctx, wm, false);
        bugWin.painter = this::drawBug;
        bugWin.toucher = this::onBugTouch;
        houseWin = new FloatWin(ctx, wm, false);
        houseWin.painter = c -> Sprite.house(c, houseX, houseY, P, houseRise, houseDoor, houseLit);
        houseWin.toucher = e -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { toggleHome(); return true; } return false; };
        updateArea();
        px = area.right + 12 * U;
        py = area.bottom - 90 * S;
        tx = area.right - 110 * S;
        ty = py;
        mode = Mode.ENTER;
        lastActivity = 0;
    }

    // ───────── размер и экран ─────────
    float textScale() { return 1f; }

    void applyScale() {
        P = Math.max(1, Math.round(prefs.size() * D * 0.8f));
        U = 2 * P;
        S = U / 5f;
        walkSpd = 80 * Math.max(0.8f, S);
        runSpd = 260 * Math.max(0.8f, S);
        pText.setTextSize(14 * D);
        pMono.setTextSize(13 * D);
        pTermText.setTextSize(13 * D);
        pTermPrompt.setTextSize(13 * D);
    }

    void setSize(int s) {
        int old = prefs.size();
        prefs.size(s);
        applyScale();
        if (s != old) {
            emit(0, px, py - 4 * U, 6, 120, 60);
            Sfx.play(s > old ? "hop" : "pop");
            if (mode == Mode.IDLE || mode == Mode.WALK)
                say(s > old ? pick(new String[]{"Я расту!", "Ого, какой я!", "Большой краб!"}) : pick(new String[]{"Я уменьшаюсь…", "Компактный режим.", "Мини-краб!"}));
        }
    }

    void updateArea() {
        try {
            WindowMetrics m = wm.getCurrentWindowMetrics();
            screen.set(m.getBounds());
            Insets in = m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            area.set(screen.left + in.left, screen.top + in.top, screen.right - in.right, screen.bottom - in.bottom);
        } catch (Exception e) {
            screen.set(0, 0, ctx.getResources().getDisplayMetrics().widthPixels, ctx.getResources().getDisplayMetrics().heightPixels);
            area.set(screen);
        }
    }

    // ───────── помощники ─────────
    <T> T pick(T[] a) { return a[rnd.nextInt(a.length)]; }
    float rand(float a, float b) { return a + rnd.nextFloat() * (b - a); }
    static float clamp(float v, float a, float b) { return v < a ? a : (v > b ? b : v); }
    static float approach(float v, float t, float step) { return v < t ? Math.min(t, v + step) : Math.max(t, v - step); }
    static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    static float dist(float ax, float ay, float bx, float by) { float dx = ax - bx, dy = ay - by; return (float) Math.sqrt(dx * dx + dy * dy); }

    void setMode(Mode m) { mode = m; modeT = 0; host.stateChanged(); }
    void setIdle(float a, float b) { setMode(Mode.IDLE); pauseLeft = rand(a, b); }
    void setIdle() { setIdle(4, 12); }

    void say(String s) {
        if (s == null || s.isEmpty()) return;
        bubble = new Bubble();
        bubble.text = s;
        bubble.hold = 1.7f + s.length() * 0.055f;
    }

    void jump(float v) { if (lift <= 0.01f) { liftV = v * S; Sfx.play("hop"); } }

    void emit(int kind, float x, float y, int count, float spread, float up) {
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.kind = kind; p.x = x; p.y = y;
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = rand(0.3f, 1f) * spread * S;
            p.vx = (float) Math.cos(a) * sp;
            p.vy = (float) Math.sin(a) * sp * 0.6f - up * S;
            p.max = p.life = rand(0.7f, 1.3f) * (kind == 1 || kind == 2 ? 1.8f : 0.9f);
            p.grav = (kind == 0 || kind == 4) ? 300 * S : 0;
            parts.add(p);
        }
    }

    void sparks(int n) { emit(0, px, py - lift - 10 * P, n, 160, 90); }

    void interrupt() {
        armsUp = false;
        pullNote = null;
        if (pendingNote != null) { pendingNote = null; }
        if (bubble != null && bubble.think) bubble = null;
        if (lapShown) { lapShown = false; emit(4, px, py - U, 5, 90, 20); }
        if (coffeeShown) { coffeeShown = false; emit(4, px + 6 * U, py - 4 * U, 4, 80, 20); }
        termRect.setEmpty();
    }

    boolean isHomeMode() { return mode == Mode.GO_HOME || mode == Mode.HOME || mode == Mode.LEAVE_HOME; }
    boolean isHome() { return mode == Mode.HOME || mode == Mode.GO_HOME; }
    boolean busy() { return isHomeMode(); }

    // ───────── движение ─────────
    boolean stepTo(float gx, float gy, float spd, float dt) {
        float dx = gx - px, dy = gy - py;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < 2.5f * S) { px = gx; py = gy; vx = vy = 0; return true; }
        float arriveR = Math.max(8 * U, spd * 0.45f);
        float want = d < arriveR ? spd * Math.max(0.18f, d / arriveR) : spd;
        double wob = Math.sin(T * 1.7 + walkPhase * 0.3) * (d > arriveR ? 0.16 : 0);
        double cs = Math.cos(wob), sn = Math.sin(wob);
        float ux = dx / d, uy = dy / d;
        float wx = (float) (ux * cs - uy * sn), wy = (float) (ux * sn + uy * cs);
        float k = 1f - (float) Math.exp(-dt * 6.5);
        vx += (wx * want - vx) * k;
        vy += (wy * want - vy) * k;
        float sp = (float) Math.sqrt(vx * vx + vy * vy);
        if (sp > 0.01f) dirXRaw = vx / sp;
        float step = sp * dt;
        if (step >= d) { px = gx; py = gy; vx = vy = 0; walkPhase += d / (2.5f * U); moving = true; return true; }
        px += vx * dt; py += vy * dt;
        walkPhase += step / (2.5f * U);
        moving = sp > 4 * S;
        curSpeed = sp;
        eyeDX = Math.abs(dx) > d * 0.3f ? (int) Math.signum(dx) : 0;
        eyeDY = dy > d * 0.7f ? 1 : (dy < -d * 0.7f ? -1 : 0);
        return false;
    }

    float[] randomPointNear(float minD, float maxD) {
        float mx = 16 * P, top = area.top + 30 * P, bot = area.bottom - 4 * P;
        for (int i = 0; i < 8; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            float dd = rand(minD, maxD) * S;
            float x = clamp(px + (float) Math.cos(ang) * dd, area.left + mx, area.right - mx);
            float y = clamp(py + (float) Math.sin(ang) * dd, top, bot);
            if (dist(x, y, px, py) > minD * S * 0.5f) return new float[]{x, y};
        }
        return new float[]{rand(area.left + mx, area.right - mx), rand(top, bot)};
    }

    // ───────── выбор занятия ─────────
    void chooseNext() {
        if (prefs.breaks() && breakAcc > 50 * 60 && notes.size() < MAX_NOTES) {
            breakAcc = 0;
            startFetch(new NoteWin(ctx, wm, D, textScale(), "Перерыв!", Texts.BREAK_NOTE, null));
            return;
        }
        boolean typing = typingLots();
        List<Object[]> opts = new ArrayList<>();
        opts.add(new Object[]{30, (Runnable) this::startWander});
        opts.add(new Object[]{8, (Runnable) () -> setIdle(2, 5)});
        if (prefs.chatter()) {
            opts.add(new Object[]{8, (Runnable) this::startThink});
            opts.add(new Object[]{7, (Runnable) () -> { say(pick(Texts.PHRASES)); setIdle(); }});
        }
        if (prefs.notes() && notes.size() < MAX_NOTES) opts.add(new Object[]{4, (Runnable) () -> startFetch(makeNote())});
        if (prefs.pictures() && notes.size() < MAX_NOTES) opts.add(new Object[]{3, (Runnable) () -> startFetch(makePicture())});
        opts.add(new Object[]{7, (Runnable) this::startSit});
        opts.add(new Object[]{5, (Runnable) this::startDance});
        opts.add(new Object[]{typing ? 60 : 9, (Runnable) this::startLaptop});
        opts.add(new Object[]{6, (Runnable) this::startCoffee});
        opts.add(new Object[]{typing ? 1 : 5, (Runnable) this::startHunt});
        opts.add(new Object[]{typing ? 1 : 4, (Runnable) this::startExercise});
        opts.add(new Object[]{4, (Runnable) this::startPeek});
        int total = 0;
        for (Object[] o : opts) total += (Integer) o[0];
        int roll = rnd.nextInt(total);
        for (Object[] o : opts) {
            if (roll < (Integer) o[0]) { ((Runnable) o[1]).run(); return; }
            roll -= (Integer) o[0];
        }
        startWander();
    }

    void startWander() {
        float[] t = randomPointNear(120, 420);
        tx = t[0]; ty = t[1];
        walkSpeed = rnd.nextDouble() < 0.15 ? walkSpd * 2.2f : walkSpd;
        sayOnArrive = null;
        setMode(Mode.WALK);
    }

    void startThink() {
        interrupt();
        thinkVerb = pick(Texts.THINK_VERBS);
        thinkVerbT = 1.8f;
        bubble = new Bubble();
        bubble.text = thinkVerb + "…";
        bubble.think = true;
        modeDur = rand(3.5f, 7f);
        setMode(Mode.THINK);
    }

    void startDance() {
        interrupt();
        modeDur = rand(2.6f, 4f);
        danceJumpT = 0;
        Sfx.play("tada");
        setMode(Mode.DANCE);
    }

    void startSit() {
        interrupt();
        sitOffX = rand(area.left + 20 * P, area.right - 20 * P);
        setMode(Mode.SIT_GO);
    }

    void startFall(float h, float v) {
        fallVY = v * S;
        fallTo = Math.min(py + h * S, area.bottom - 2 * P);
        if (fallTo < py) fallTo = py;
        setMode(Mode.FALL);
    }

    // ───────── записки ─────────
    NoteWin makeNote() {
        String body = rnd.nextInt(Texts.NOTES.length + 1) == 0 ? Texts.portrait() : pick(Texts.NOTES);
        return new NoteWin(ctx, wm, D, textScale(), pick(Texts.NOTE_TITLES), body, null);
    }

    NoteWin makePicture() {
        artNo++;
        Painter.Art a = Painter.paint(rnd, artNo);
        return new NoteWin(ctx, wm, D, textScale(), "«" + a.title + "»", null, a.bmp);
    }

    void startFetch(NoteWin nf) {
        interrupt();
        pendingNote = nf;
        pullSide = (px - area.left < area.right - px) ? -1 : 1;
        float yMin = area.top + 12 * P + nf.h / 2f + 8, yMax = Math.min(area.bottom - 4 * P, area.bottom + 12 * P - nf.h / 2f - 8);
        if (yMax < yMin) yMax = yMin;
        pullY = rand(yMin, yMax);
        tx = pullSide < 0 ? area.left + 16 * P : area.right - 16 * P;
        ty = pullY;
        walkSpeed = walkSpd * 1.5f;
        setMode(Mode.FETCH_GO);
    }

    void placeNote() {
        if (pullNote == null || pullNote.closed) return;
        int nx = pullSide < 0 ? (int) (px - 14 * P - pullNote.w + 2 * P) : (int) (px + 12 * P);
        int ny = (int) (py - lift - 12 * P - pullNote.h / 2f);
        pullNote.moveTo(nx, ny);
    }

    void registerNote(NoteWin n) {
        notes.add(n);
        n.onClosed = nn -> notes.remove(nn);
    }

    void clearNotes() {
        for (NoteWin n : new ArrayList<>(notes)) n.close();
        notes.clear();
    }

    // ───────── ноутбук ─────────
    void startLaptop() {
        interrupt();
        lapLines.clear();
        lapTyped.setLength(0);
        List<String> pool = new ArrayList<>();
        Collections.addAll(pool, Texts.LAPTOP_LINES);
        Collections.shuffle(pool, rnd);
        int n = 3 + rnd.nextInt(3);
        lapLines.addAll(pool.subList(0, n));
        termLongest = "";
        for (String l : lapLines) if (l.length() > termLongest.length()) termLongest = l;
        lapLine = 0; lapChars = 0; lapPause = 0.4f; lapTapT = 0;
        lapLid = 1; lapRise = 1; lapT = 0;
        lap = Lap.PULL;
        armsUp = true;
        modeDur = 0;
        setMode(Mode.LAPTOP);
    }

    boolean userTyping() { return prefs.typeAlong() && T - lastUserTap < 1.2f; }
    boolean typingLots() { return prefs.typeAlong() && taps.size() >= 15; }

    void lapTypeChar() {
        if (lapLine >= lapLines.size()) return;
        String line = lapLines.get(lapLine);
        if (lapChars < line.length()) {
            lapChars++;
            tapSide ^= 1;
            tapShowT = 0.07f;
            Sfx.key();
            if (rnd.nextDouble() < 0.12) {
                Particle p = new Particle();
                p.kind = 6; p.var = rnd.nextInt(P_CODE.length);
                p.x = px + rand(-12, 12) * P; p.y = py - 18 * P; p.vx = rand(-15, 15) * S; p.vy = -45 * S; p.life = p.max = 1.1f;
                parts.add(p);
            }
            if (lapChars >= line.length()) lapPause = 0.35f;
            return;
        }
        lapTyped.append(line).append('\n');
        lapLine++;
        if (lapLine >= lapLines.size()) {
            if (userTyping() && modeT < 90) {
                String next = pick(Texts.LAPTOP_LINES);
                lapLines.add(next);
                if (next.length() > termLongest.length()) termLongest = next;
            } else { lap = Lap.DONE; lapT = 0; return; }
        }
        lapChars = 0;
        lapPause = userTyping() ? 0.1f : rand(0.5f, 1.3f);
    }

    void updateLaptop(float dt, int userTaps) {
        lapT += dt;
        tapShowT -= dt;
        switch (lap) {
            case PULL:
                if (lapT > 0.25f && !lapShown) { lapShown = true; emit(4, px, py, 6, 110, 30); Sfx.play("pop"); }
                if (lapShown) lapRise = Math.max(0, lapRise - dt / 0.25f);
                if (lapT > 0.6f) { armsUp = false; lap = Lap.OPEN; lapT = 0; Sfx.play("lid"); }
                break;
            case OPEN:
                lapLid = Math.min(8, 1 + lapT / 0.35f * 7);
                eyeDY = 0; eyeDX = 0;
                if (lapT > 0.4f) { lapLid = 8; lap = Lap.TYPE; lapT = 0; }
                break;
            case TYPE: {
                boolean ut = userTyping();
                if (lapPause > 0) {
                    lapPause -= dt;
                    if (lapPause > 0.3f) eyeDY = -1;
                    if (ut && userTaps > 0) lapPause = 0;
                } else if (ut) {
                    for (int i = 0; i < userTaps && lap == Lap.TYPE; i++) lapTypeChar();
                } else {
                    eyeDY = 0;
                    lapTapT -= dt;
                    if (lapTapT <= 0) {
                        lapTypeChar();
                        lapTapT = rand(0.07f, 0.19f);
                        if (rnd.nextDouble() < 0.05) lapTapT += 0.5f;
                    }
                }
                if (lapPause <= 0 && rnd.nextDouble() < dt * 0.4) eyeDX = rnd.nextInt(3) - 1;
                break;
            }
            case DONE:
                happyT = 0.3f;
                if (lapT > 0.5f && modeDur == 0) {
                    modeDur = 1;
                    if (prefs.notes() && notes.size() < MAX_NOTES && rnd.nextDouble() < 0.3) printDraft();
                    else say(pick(Texts.LAPTOP_DONE));
                }
                if (lapT > 1.1f) { lap = Lap.CLOSE; lapT = 0; }
                break;
            case CLOSE:
                lapLid = Math.max(1, 8 - lapT / 0.3f * 7);
                if (lapT > 0.35f) { lapLid = 1; Sfx.play("lid"); lap = Lap.STOW; lapT = 0; armsUp = true; }
                break;
            case STOW:
                lapRise = Math.min(1, lapT / 0.25f);
                if (lapT > 0.3f) { lapShown = false; armsUp = false; emit(4, px, py, 5, 90, 20); setIdle(); }
                break;
        }
    }

    void printDraft() {
        String text = lapTyped.toString().trim();
        if (text.isEmpty()) { say(pick(Texts.LAPTOP_DONE)); return; }
        NoteWin nf = new NoteWin(ctx, wm, D, textScale(), "Черновик Клодика", text, null);
        int x = (int) (px + 16 * P);
        if (x + nf.w > area.right) x = (int) (px - 16 * P - nf.w);
        x = (int) clamp(x, area.left, area.right - nf.w);
        int y = (int) clamp(py - 8 * P - nf.h, area.top, area.bottom - nf.h);
        registerNote(nf);
        nf.moveTo(x, y);
        Sfx.play("pop");
        say("Распечатал!");
    }

    // ───────── кофе, зарядка, баг, ку-ку ─────────
    void chime(int h) {
        String extra = "";
        if (h == 13) extra = " Обед?";
        else if (h == 16) extra = " Время чая!";
        else if (h == 18) extra = " Конец рабочего дня?";
        else if (h >= 23 || h < 5) extra = " Пора спать!";
        else if (h == 9) extra = " Хорошего дня!";
        Sfx.play("tada");
        say("Уже " + h + ":00!" + extra);
        jump(260);
    }

    void startCoffee() { interrupt(); stage = 0; stageT = 0; coffeeSip = 0; coffeeShown = false; setMode(Mode.COFFEE); }

    void updateCoffee(float dt) {
        stageT += dt;
        switch (stage) {
            case 0:
                if (stageT > 0.3f) { coffeeShown = true; Sfx.play("pop"); emit(4, px + 12 * P, py - 8 * P, 4, 70, 20); stage = 1; stageT = 0; }
                break;
            case 1: case 3: case 5:
                coffeeSip = approach(coffeeSip, 0, 3 * dt);
                if (rnd.nextDouble() < dt * 3) steam();
                if (stageT > 1.3f) { stage++; stageT = 0; }
                break;
            case 2: case 4: case 6:
                coffeeSip = approach(coffeeSip, 1, 3 * dt);
                eyeDY = 0; eyeDX = 1;
                if (coffeeSip >= 1) happyT = 0.6f;
                if (stageT > 0.9f) {
                    if (stage == 2 && rnd.nextDouble() < 0.6) say(pick(new String[]{"Ах…", "Мм, вкусно.", "Кофе — это код наоборот."}));
                    stage++; stageT = 0;
                    if (stage == 7) stage = 8;
                }
                break;
            default:
                coffeeSip = approach(coffeeSip, 0, 3 * dt);
                if (stageT > 0.4f) {
                    coffeeShown = false;
                    emit(4, px + 12 * P, py - 8 * P, 4, 70, 20);
                    if (rnd.nextDouble() < 0.5) say(pick(new String[]{"Заряжен!", "Теперь можно дальше.", "Хорошо пошёл."}));
                    setIdle();
                }
        }
    }

    void steam() {
        float[] h = Sprite.hand(currentPose(), true);
        float wx = px - 14 * P + h[0] * P, wy = py - 16 * P - lift + (h[1] - 5) * P;
        Particle p = new Particle();
        p.kind = 7; p.x = wx + rand(-1, 1) * P; p.y = wy; p.vx = rand(-4, 4) * S; p.vy = -22 * S; p.life = p.max = 1.2f;
        parts.add(p);
    }

    void startExercise() { interrupt(); stage = 0; stageT = 0; say("Зарядка!"); setMode(Mode.EXERCISE); }

    void updateExercise(float dt) {
        stageT += dt;
        if (stageT < 0.55f) return;
        stageT = 0;
        stage++;
        String[] count = {"Раз!", "Два!", "Три!", "Четыре!"};
        if (stage <= 8) {
            armsUp = (stage % 2) == 1;
            if (stage % 2 == 1) jump(240);
            if (stage % 2 == 0 && prefs.chatter()) say(count[(stage / 2 - 1) % 4]);
            if (stage == 8) happyT = 1;
        } else {
            armsUp = false;
            say(pick(new String[]{"Фух! Ты тоже разомнись.", "Зарядка сделана!", "Чувствую себя бодрым."}));
            sparks(6);
            setIdle();
        }
    }

    void startHunt() {
        interrupt();
        double ang = rnd.nextDouble() * Math.PI * 2;
        float d = rand(200, 380) * S;
        bugX = clamp(px + (float) Math.cos(ang) * d, area.left + 20, area.right - 20);
        bugY = clamp(py + (float) Math.sin(ang) * d, area.top + 40, area.bottom - 10);
        bugVX = bugVY = 0;
        bugShown = true; bugTurnT = 0;
        emit(4, bugX, bugY, 5, 60, 10);
        say(pick(new String[]{"Баг! Ловлю!", "Там баг!", "Ага, попался, баг!"}));
        setMode(Mode.HUNT);
    }

    void updateBug(float dt, boolean chased) {
        float dx = bugX - px, dy = bugY - py, d = (float) Math.sqrt(dx * dx + dy * dy) + 0.01f;
        bugTurnT -= dt;
        float spd = 45 * S, gx, gy;
        if (chased && d < 150 * S) {
            spd = 120 * S;
            gx = dx / d; gy = dy / d;
            double wig = Math.sin(T * 9) * 0.6;
            float c = (float) Math.cos(wig), s = (float) Math.sin(wig);
            float rx = gx * c - gy * s, ry = gx * s + gy * c;
            gx = rx; gy = ry;
        } else {
            if (bugTurnT <= 0 || (bugVX == 0 && bugVY == 0)) {
                bugTurnT = rand(0.4f, 1.2f);
                double ang = rnd.nextDouble() * Math.PI * 2;
                bugVX = (float) Math.cos(ang); bugVY = (float) Math.sin(ang);
            }
            gx = bugVX; gy = bugVY;
        }
        float k = 1f - (float) Math.exp(-dt * 8);
        bugVX += (gx - bugVX) * k;
        bugVY += (gy - bugVY) * k;
        bugX = clamp(bugX + bugVX * spd * dt, area.left + 8, area.right - 8);
        bugY = clamp(bugY + bugVY * spd * dt, area.top + 20, area.bottom - 6);
        if (!chased && mode != Mode.HUNT && rnd.nextDouble() < dt * 0.5) { bugShown = false; emit(4, bugX, bugY, 4, 50, 10); }
    }

    void updateHunt(float dt) {
        updateBug(dt, true);
        float gx = bugX, gy = bugY + 2 * P;
        stepTo(gx, gy, runSpd * 0.62f, dt);
        if (dist(px, py, gx, gy) < 7 * P && lift <= 0) {
            jump(330);
            bugShown = false;
            emit(0, bugX, bugY - 2 * U, 8, 150, 80);
            Sfx.play("tada");
            happyT = 1.5f;
            say(pick(new String[]{"Поймал баг!", "Баг пофикшен!", "Минус один баг.", "Ещё один в коллекцию."}));
            setIdle(2, 4);
            return;
        }
        if (modeT > 12) { say(pick(new String[]{"Ушёл в продакшн…", "Это не баг, это фича. Отпускаю.", "Эх, шустрый баг."})); setIdle(2, 4); }
    }

    void startPeek() {
        interrupt();
        peekSide = (px - area.left < area.right - px) ? -1 : 1;
        peekEdge = peekSide < 0 ? screen.left : screen.right;
        stage = 0; stageT = 0;
        tx = peekSide < 0 ? area.left + 16 * P : area.right - 16 * P;
        ty = clamp(py, area.top + 30 * P, area.bottom - 4 * P);
        setMode(Mode.PEEK);
    }

    void updatePeek(float dt) {
        float edge = peekEdge;
        stageT += dt;
        switch (stage) {
            case 0: if (stepTo(tx, ty, walkSpd * 1.4f, dt)) { stage = 1; stageT = 0; tx = edge + peekSide * 18 * P; } break;
            case 1: if (stepTo(tx, ty, walkSpd * 1.2f, dt)) { stage = 2; stageT = 0; modeDur = rand(1.2f, 2.5f); } break;
            case 2: if (stageT > modeDur) { stage = 3; stageT = 0; tx = edge - peekSide * 6 * P; } break;
            case 3:
                if (stepTo(tx, ty, walkSpd * 2f, dt)) {
                    eyeDX = -peekSide;
                    say(pick(new String[]{"Ку-ку!", "Бу!", "А вот и я!"}));
                    Sfx.play("hop");
                    stage = 4; stageT = 0;
                }
                break;
            case 4: eyeDX = -peekSide; if (stageT > 1.4f) { stage = 5; tx = edge - peekSide * rand(80, 200) * S; } break;
            default: if (stepTo(tx, ty, walkSpd, dt)) setIdle();
        }
    }

    // ───────── домик ─────────
    void toggleHome() {
        if (mode == Mode.HOME) leaveHome();
        else if (mode == Mode.GO_HOME) { if (inside) leaveHome(); else { say("Ладно, ещё погуляю!"); setIdle(2, 4); } }
        else if (mode != Mode.LEAVE_HOME) goHome();
    }

    float doorX() { return houseX + Sprite.houseDoorX(P); }

    void goHome() {
        interrupt();
        float side = px + 150 * S + 16 * P < area.right ? 1 : -1;
        houseX = (int) clamp(px + side * 150 * S, area.left + 18 * P, area.right - 18 * P);
        houseY = (int) clamp(py - 10 * S, area.top + 40 * P, area.bottom - 50 * S);
        houseShown = true; houseRise = 1; houseDoor = 0; houseLit = false; inside = false; houseT = 0;
        tx = doorX(); ty = houseY;
        say(pick(new String[]{"Домой!", "Пойду отдохну.", "Я в домик!"}));
        Sfx.play("pop");
        setMode(Mode.GO_HOME);
    }

    void leaveHome() {
        interrupt();
        if (houseY < 0 || !area.contains(houseX, houseY)) {
            houseX = (int) (area.right - 120 * S);
            houseY = (int) (area.bottom - 60 * S);
        }
        houseShown = true; houseRise = 1; houseDoor = 0; houseLit = true; inside = true; houseT = 0;
        px = doorX(); py = houseY; vx = vy = 0;
        tx = clamp(px + rand(-30, 30) * S, area.left + 16 * P, area.right - 16 * P);
        ty = Math.min(py + 45 * S, area.bottom - 4 * P);
        Sfx.play("pop");
        setMode(Mode.LEAVE_HOME);
    }

    void updateHouse(float dt) {
        houseT += dt;
        if (mode == Mode.GO_HOME) {
            if (!inside) houseRise = Math.max(0, houseRise - dt / 0.35f);
            if (houseRise <= 0 && !inside) houseDoor = Math.min(1, houseDoor + dt / 0.25f);
            if (!inside) {
                if (stepTo(tx, ty, walkSpd * 1.6f, dt) && houseDoor >= 1) { inside = true; houseT = 0; Sfx.play("lid"); bubble = null; }
            } else {
                houseDoor = Math.max(0, houseDoor - dt / 0.25f);
                if (houseT > 0.35f && !houseLit) { houseLit = true; Sfx.play("pop"); }
                if (houseT > 0.5f && (int) (houseT * 3) != (int) ((houseT - dt) * 3)) emit(4, houseX + 6.5f * P, houseY - 28 * P, 1, 20, 40);
                if (houseT > 1.6f) houseRise = Math.min(1, houseRise + dt / 0.45f);
                if (houseRise >= 1) { houseShown = false; parts.clear(); setMode(Mode.HOME); }
            }
        } else if (mode == Mode.LEAVE_HOME) {
            if (houseRise > 0) { houseRise = Math.max(0, houseRise - dt / 0.35f); return; }
            if (inside) {
                houseDoor = Math.min(1, houseDoor + dt / 0.25f);
                if (houseDoor >= 1) { inside = false; Sfx.play("hop"); }
                return;
            }
            if (stepTo(tx, ty, walkSpd, dt)) {
                houseLit = false;
                say(pick(new String[]{"Я вернулся!", "Погуляем?", "Снова тут!"}));
                jump(260);
                setIdle(2, 4);
            }
        } else if (houseShown) {
            houseDoor = Math.max(0, houseDoor - dt / 0.25f);
            if (houseDoor <= 0) houseRise = Math.min(1, houseRise + dt / 0.4f);
            if (houseRise >= 1) { houseShown = false; inside = false; }
        }
    }

    // ───────── команды ─────────
    void cmdSummon() {
        if (isHomeMode()) { if (mode == Mode.HOME) leaveHome(); return; }
        interrupt();
        tx = (area.left + area.right) / 2f + rand(-40, 40) * S;
        ty = area.bottom - 120 * S;
        walkSpeed = runSpd * 0.8f;
        sayOnArrive = pick(Texts.SUMMON);
        setMode(Mode.WALK);
    }

    void command(String c) {
        if (c == null) return;
        if (c.equals("home")) { toggleHome(); return; }
        if (c.equals("summon")) { cmdSummon(); return; }
        if (c.equals("clear")) { clearNotes(); return; }
        if (busy()) return;
        lastActivity = T;
        if (mode == Mode.SLEEP) setIdle(1, 2);
        switch (c) {
            case "laptop": startLaptop(); break;
            case "coffee": startCoffee(); break;
            case "hunt": startHunt(); break;
            case "exercise": startExercise(); break;
            case "peek": startPeek(); break;
            case "dance": startDance(); break;
            case "think": startThink(); break;
            case "sit": startSit(); break;
            case "note":
                if (notes.size() >= MAX_NOTES) say("Уже много записок! Почитай сначала эти.");
                else startFetch(makeNote());
                break;
            case "picture":
                if (notes.size() >= MAX_NOTES) say("Стены кончились! Убери пару картин.");
                else startFetch(makePicture());
                break;
        }
    }

    // ───────── касания ─────────
    boolean hitCrab(float x, float y) {
        if (mode == Mode.HOME || inside) return false;
        float top = py - lift - (mode == Mode.SLEEP ? 11 : (armsUp ? 22 : 17)) * P;
        return x >= px - 15 * P && x <= px + 15 * P && y >= top && y <= py + (mode == Mode.SIT ? 3 : 1) * P;
    }

    int pendingTaps;

    void onUserTap() {
        lastActivity = T;
        lastUserTap = T;
        pendingTaps++;
        if (taps.size() < 200) taps.add(T);
    }

    boolean onCrabTouch(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_OUTSIDE:
                onUserTap();
                return false;
            case MotionEvent.ACTION_DOWN:
                lastActivity = T;
                if (!hitCrab(x, y)) {
                    if (bubble != null && bubbleRect.contains(x, y) && !bubble.think) { bubble = null; return true; }
                    return false;
                }
                pressed = true; dragging = false; longFired = false;
                downX = x; downY = y; downT = T; lastTX = x; pathLen = 0; reversals = 0; lastSign = 0;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!pressed) return false;
                float dx = x - lastTX;
                pathLen += Math.abs(dx);
                if (Math.abs(dx) > 2 * D) {
                    int sg = (int) Math.signum(dx);
                    if (lastSign != 0 && sg != lastSign) reversals++;
                    lastSign = sg;
                    lastTX = x;
                }
                if (dragging) { dragOffXApply(x, y); return true; }
                float net = dist(x, y, downX, downY);
                if (net > (reversals == 0 ? 14 * P : 34 * P)) beginDrag(x, y);
                else if (reversals >= 3) { reversals = 0; onPet(); }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (!pressed) return false;
                if (dragging) endDrag();
                else if (!longFired && pathLen < 16 * D && T - downT < 0.6f) onClick();
                pressed = false; dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) endDrag();
                pressed = false; dragging = false;
                return true;
        }
        return false;
    }

    void dragOffXApply(float x, float y) { dragTargetX = x + dragOffX; dragTargetY = y + dragOffY; }
    float dragTargetX, dragTargetY;

    void beginDrag(float x, float y) {
        if (isHomeMode()) return;
        interrupt();
        dragging = true;
        dragOffX = px - downX; dragOffY = py - downY;
        dragOffXApply(x, y);
        lift = 0; liftV = 0;
        if (rnd.nextDouble() < 0.6) say(pick(Texts.DRAG));
        Sfx.play("grab");
        setMode(Mode.DRAGGED);
    }

    void endDrag() {
        if (mode != Mode.DRAGGED) return;
        startFall(16, 0);
    }

    boolean onBugTouch(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_DOWN || !bugShown) return false;
        bugShown = false;
        emit(0, bugX, bugY, 8, 150, 80);
        Sfx.play("tada");
        if (!busy()) {
            interrupt();
            happyT = 1.5f;
            say(pick(new String[]{"Ты поймал баг! Ура!", "Вот это реакция!", "Команда мечты!"}));
            jump(300);
            setIdle(2, 4);
        }
        return true;
    }

    void onClick() {
        if (mode == Mode.SLEEP) { wakeUp(); return; }
        if (isHomeMode()) return;
        if (mode == Mode.LAPTOP && lap == Lap.TYPE) { eyeDY = -1; say(pick(Texts.LAPTOP_BUSY)); return; }
        clicks.add(T);
        clicks.removeIf(t -> T - t > 3f);
        sparks(5);
        if (clicks.size() >= 5) {
            clicks.clear();
            interrupt();
            say(pick(Texts.ANNOYED));
            float[] t = randomPointNear(300, 600);
            tx = t[0]; ty = t[1];
            walkSpeed = runSpd;
            sayOnArrive = null;
            setMode(Mode.WALK);
            return;
        }
        jump(380);
        if (mode == Mode.THINK || mode == Mode.DANCE) setIdle(2, 4);
        say(pick(Texts.CLICK));
    }

    void onPet() {
        happyT = 2.5f;
        emit(1, px, py - lift - 16 * P, 3, 60, 60);
        Sfx.play("purr");
        if (mode != Mode.SLEEP && rnd.nextDouble() < 0.7) say(pick(Texts.PET));
    }

    void wakeUp() {
        say(pick(Texts.WAKE));
        liftV = 0; lift = 0;
        jump(300);
        setIdle(2, 4);
    }

    void onScreenOn() {
        lastActivity = T;
        if (mode == Mode.SLEEP) wakeUp();
        else if (!isHomeMode() && prefs.chatter() && rnd.nextDouble() < 0.4) say(pick(Texts.SCREEN_ON));
    }

    // ───────── кадр ─────────
    void update(float dt) {
        T += dt;
        areaT -= dt;
        if (areaT <= 0) { areaT = 1; updateArea(); }
        if (mode == Mode.HOME) { bubble = null; return; }

        taps.removeIf(t -> T - t > 8f);
        int userTaps = pendingTaps;
        pendingTaps = 0;
        float idle = T - lastActivity;
        if (idle < 90) breakAcc += dt;
        if (idle > 150 && (mode == Mode.IDLE || mode == Mode.WALK || mode == Mode.THINK || mode == Mode.DANCE)) {
            interrupt(); bubble = null; zT = 0.6f; setMode(Mode.SLEEP);
        }

        nextBlink -= dt;
        if (nextBlink <= 0) { blinkT = 0.16f; nextBlink = rand(2.5f, 6f); if (rnd.nextDouble() < 0.15) nextBlink = 0.3f; }
        blinkT -= dt; happyT -= dt; squashT -= dt;

        if (lift > 0 || liftV != 0) {
            liftV -= 1800 * S * dt;
            lift += liftV * dt;
            if (lift <= 0) { lift = 0; liftV = 0; squashT = 0.14f; }
        }

        eyeFX = approach(eyeFX, eyeDX * 2, 30 * dt);
        eyeFY = approach(eyeFY, clamp(eyeDY * 2, -2, 2), 30 * dt);
        boolean upAll = armsUp || mode == Mode.DRAGGED;
        armFL = approach(armFL, upAll ? 1 : 0, 7 * dt);
        if (waveT > 0 && !upAll) armFR = Math.sin(T * 15) > 0 ? 1f : 0.5f;
        else armFR = approach(armFR, upAll ? 1 : 0, 7 * dt);
        waveT -= dt;

        if (pressed && !dragging && !longFired && pathLen < 12 * D && T - downT > 0.7f) {
            longFired = true; pressed = false;
            host.openSettings();
        }

        moving = false;
        modeT += dt;
        switch (mode) {
            case ENTER:
                if (stepTo(tx, ty, walkSpd * 1.2f, dt)) { say(Texts.greeting()); jump(300); setIdle(3, 5); }
                break;
            case LAPTOP: updateLaptop(dt, userTaps); break;
            case GO_HOME: case LEAVE_HOME: updateHouse(dt); break;
            case COFFEE: updateCoffee(dt); break;
            case EXERCISE: updateExercise(dt); break;
            case HUNT: updateHunt(dt); break;
            case PEEK: updatePeek(dt); break;
            case IDLE:
                pauseLeft -= dt;
                if (typingLots() && pauseLeft > 0.8f) pauseLeft = 0.8f;
                lookT -= dt;
                if (lookT <= 0) { lookT = rand(0.8f, 2.5f); eyeDX = rnd.nextInt(3) - 1; eyeDY = rnd.nextDouble() < 0.2 ? -1 : 0; }
                if (pauseLeft <= 0) {
                    if (!area.contains((int) px, (int) py)) {
                        tx = clamp(px, area.left + 16 * P, area.right - 16 * P);
                        ty = clamp(py, area.top + 30 * P, area.bottom - 4 * P);
                        walkSpeed = walkSpd; sayOnArrive = null; setMode(Mode.WALK);
                    } else chooseNext();
                }
                break;
            case WALK:
                if (stepTo(tx, ty, walkSpeed, dt)) {
                    if (sayOnArrive != null) { say(sayOnArrive); sayOnArrive = null; jump(250); }
                    setIdle();
                }
                break;
            case THINK:
                eyeDY = -1;
                thinkVerbT -= dt;
                if (thinkVerbT <= 0) {
                    thinkVerbT = 1.8f;
                    thinkVerb = pick(Texts.THINK_VERBS);
                    if (bubble != null && bubble.think) bubble.text = thinkVerb + "…";
                    eyeDX = rnd.nextInt(3) - 1;
                }
                if (bubble == null || !bubble.think) { setIdle(); break; }
                if (modeT > modeDur) { bubble = null; say(pick(Texts.THINK_RESULTS)); if (rnd.nextDouble() < 0.5) sparks(6); setIdle(); }
                break;
            case FETCH_GO:
                if (pendingNote == null) { setIdle(); break; }
                if (stepTo(tx, ty, walkSpeed, dt)) {
                    NoteWin nf = pendingNote; pendingNote = null;
                    pullNote = nf;
                    registerNote(nf);
                    armsUp = true;
                    placeNote();
                    float minX, maxX;
                    if (pullSide < 0) { minX = area.left + nf.w + 14 * P + 16; maxX = area.right - 16 * P; }
                    else { minX = area.left + 16 * P; maxX = area.right - nf.w - 14 * P - 16; }
                    if (maxX < minX) maxX = minX;
                    float span = Math.min(maxX - minX, 200 * S);
                    tx = pullSide < 0 ? minX + rand(0, span) : maxX - rand(0, span);
                    ty = pullY;
                    Sfx.play("grab");
                    setMode(Mode.FETCH_PULL);
                }
                break;
            case FETCH_PULL:
                if (pullNote == null || pullNote.closed) { pullNote = null; armsUp = false; say("Эй, я же нёс!"); setIdle(2, 4); break; }
                if (pullNote.touched) { pullNote = null; armsUp = false; say("Ладно, держи сам."); setIdle(2, 4); break; }
                {
                    boolean arrived = stepTo(tx, ty, walkSpd * 0.75f, dt);
                    eyeDX = pullSide;
                    placeNote();
                    if (arrived) {
                        boolean pic = pullNote.isPicture;
                        pullNote = null; armsUp = false;
                        Sfx.play("pop");
                        say(pic ? pick(Texts.PAINTED) : pick(Texts.DELIVERED));
                        sparks(6);
                        setIdle(3, 6);
                    }
                }
                break;
            case SIT_GO:
                if (stepTo(sitOffX, area.top + 4 * P, walkSpd * 1.4f, dt)) {
                    modeDur = rand(10, 22); sitT = 0;
                    Sfx.play("hop");
                    if (prefs.chatter() && rnd.nextDouble() < 0.5) say(pick(Texts.SIT));
                    setMode(Mode.SIT);
                } else if (modeT > 15) setIdle();
                break;
            case SIT:
                py = area.top + 4 * P;
                sitT += dt;
                lookT -= dt;
                if (lookT <= 0) { lookT = rand(1f, 3f); eyeDX = rnd.nextInt(3) - 1; eyeDY = rnd.nextDouble() < 0.5 ? 1 : 0; }
                if (modeT > modeDur) startFall(60, -220);
                break;
            case FALL:
                fallVY += 1600 * S * dt;
                py += fallVY * dt;
                if (fallVY > 0 && py >= fallTo) {
                    py = fallTo;
                    squashT = 0.15f;
                    emit(4, px, py, 6, 120, 20);
                    Sfx.play("ouch");
                    if (rnd.nextDouble() < 0.35) say(pick(Texts.LAND));
                    setIdle(1, 3);
                }
                break;
            case SLEEP:
                zT -= dt;
                if (zT <= 0) {
                    zT = 1.4f;
                    Particle p = new Particle();
                    p.kind = 2; p.x = px + 8 * P; p.y = py - 12 * P; p.vx = 14 * S; p.vy = -26 * S; p.life = p.max = 2.6f;
                    parts.add(p);
                }
                if (T - lastActivity < 1f) wakeUp();
                break;
            case DRAGGED:
                px = dragTargetX; py = dragTargetY;
                eyeDY = 1; eyeDX = 0;
                break;
            case DANCE:
                danceJumpT -= dt;
                if (lift <= 0 && danceJumpT <= 0) {
                    liftV = 280 * S;
                    danceJumpT = 0.08f;
                    armsUp = !armsUp;
                    eyeDX = rnd.nextInt(3) - 1;
                    Particle p = new Particle();
                    p.kind = 3; p.x = px + rand(-16, 16) * P; p.y = py - 18 * P; p.vx = rand(-20, 20) * S; p.vy = -40 * S; p.life = p.max = 1.3f;
                    parts.add(p);
                }
                happyT = 0.3f;
                if (modeT > modeDur && lift <= 0) { armsUp = false; setIdle(); }
                break;
            default:
                break;
        }

        if (houseShown && !isHomeMode()) updateHouse(dt);
        if (bugShown && mode != Mode.HUNT) updateBug(dt, false);
        moveAmt = approach(moveAmt, moving ? 1 : 0, (moving ? 6 : 4) * dt);
        moveDirX = approach(moveDirX, dirXRaw, 5 * dt);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour != lastChimeHour && Calendar.getInstance().get(Calendar.MINUTE) == 0) {
            lastChimeHour = hour;
            if (mode == Mode.IDLE || mode == Mode.WALK || mode == Mode.SIT) chime(hour);
        }
        if (!moving) {
            walkPhase = approach(walkPhase, Math.round(walkPhase), 5 * dt);
            curSpeed = 0;
            vx *= 0.8f; vy *= 0.8f;
        }

        for (int i = parts.size() - 1; i >= 0; i--) {
            Particle p = parts.get(i);
            p.life -= dt;
            if (p.life <= 0) { parts.remove(i); continue; }
            p.vy += p.grav * dt;
            p.x += p.vx * dt; p.y += p.vy * dt;
            if (p.kind == 2 || p.kind == 1) p.x += (float) Math.sin(T * 4 + i) * 8 * S * dt;
        }

        if (bubble != null && !bubble.think) {
            if (bubble.shown < bubble.text.length()) {
                int before = (int) bubble.shown;
                bubble.shown += 34 * dt;
                if ((int) bubble.shown / 2 != before / 2) Sfx.blip();
            } else {
                bubble.hold -= dt;
                if (bubble.hold <= 0) bubble = null;
            }
        }
        layoutBubble();
    }

    /** Нужны ли сейчас кадры (дома всё спит — экономим батарею). */
    boolean needsFrames() { return mode != Mode.HOME; }

    // ───────── облачко и терминал ─────────
    float headTop() {
        if (mode == Mode.SLEEP) return py - 11 * P;
        return py - lift - (armsUp ? 21 : 16) * P;
    }

    List<String> wrap(String text, Paint p, float maxW) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n")) {
            String[] words = para.split(" ");
            StringBuilder line = new StringBuilder();
            for (String w : words) {
                String cand = line.length() == 0 ? w : line + " " + w;
                if (p.measureText(cand) > maxW && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(w); }
                else line = new StringBuilder(cand);
            }
            out.add(line.toString());
        }
        return out;
    }

    void layoutBubble() {
        termRect.setEmpty();
        int b = Math.max(2, Math.round(2 * D));
        float padX = 9 * D, padY = 6 * D;
        if (bubble == null && mode == Mode.LAPTOP && lap == Lap.TYPE) {
            float tw = pTermText.measureText("> " + termLongest + "_"), th = pTermText.getFontSpacing();
            float w = tw + 2 * (b + padX), h = th + 2 * (b + padY);
            float x = clamp(px - w / 2, screen.left + 4, screen.right - w - 4);
            float y = clamp(headTop() - 2 * P - 2 * b - h, screen.top + 4, screen.bottom - h - 4);
            termRect.set(x, y, x + w, y + h);
        }
        if (bubble == null) { bubbleRect.setEmpty(); return; }
        float icon = bubble.think ? 5 * P + 6 * D : 0;
        bubbleLines = wrap(bubble.text, pText, 230 * D);
        float tw = 0;
        for (String l : bubbleLines) tw = Math.max(tw, pText.measureText(l));
        float th = pText.getFontSpacing() * bubbleLines.size();
        float w = tw + 2 * (b + padX) + icon, h = th + 2 * (b + padY);
        float x = clamp(px - w / 2, screen.left + 4, screen.right - w - 4);
        float y = clamp(headTop() - 2 * P - 2 * b - h, screen.top + 4, screen.bottom - h - 4);
        bubbleRect.set(x, y, x + w, y + h);
    }

    void drawBox(Canvas c, RectF rf, Paint border, Paint fill) {
        int b = Math.max(2, Math.round(2 * D));
        float l = Math.round(rf.left), t = Math.round(rf.top), r = Math.round(rf.right), bt = Math.round(rf.bottom);
        c.drawRect(l + b, t, r - b, bt, border);
        c.drawRect(l, t + b, r, bt - b, border);
        c.drawRect(l + b, t + b, r - b, bt - b, fill);
        if (bt < headTop()) {
            float x = Math.round(clamp(px, l + 4 * b, r - 4 * b));
            c.drawRect(x - b, bt - b, x + b, bt, fill);
            c.drawRect(x - 2 * b, bt, x + 2 * b, bt + b, border);
            c.drawRect(x - b, bt, x + b, bt + b, fill);
            c.drawRect(x - b, bt + b, x + b, bt + 2 * b, border);
        }
    }

    void drawBubble(Canvas c) {
        if (bubble == null || bubbleRect.isEmpty()) return;
        drawBox(c, bubbleRect, pInk, pWhite);
        int b = Math.max(2, Math.round(2 * D));
        float padX = 9 * D, padY = 6 * D, icon = 0;
        if (bubble.think) {
            icon = 5 * P + 6 * D;
            int[] seq = {0, 1, 2, 3, 4, 3, 2, 1};
            Sprite.pattern(c, Sprite.pBody, bubbleRect.left + b + padX + 2.5f * P, bubbleRect.centerY(), P, SPINNER[seq[(int) (T * 8) % 8]]);
        }
        int left = bubble.think ? Integer.MAX_VALUE : (int) bubble.shown;
        float y = bubbleRect.top + b + padY - pText.ascent();
        for (String l : bubbleLines) {
            if (left <= 0) break;
            String vis = l.length() <= left ? l : l.substring(0, left);
            left -= l.length() + 1;
            c.drawText(vis, bubbleRect.left + b + padX + icon, y, pText);
            y += pText.getFontSpacing();
        }
    }

    void drawTerm(Canvas c) {
        if (termRect.isEmpty() || lapLine >= lapLines.size()) return;
        drawBox(c, termRect, Sprite.pBody, pTerm);
        int b = Math.max(2, Math.round(2 * D));
        float x = termRect.left + b + 8 * D, y = termRect.top + b + 6 * D - pTermText.ascent();
        c.drawText("> ", x, y, pTermPrompt);
        float px0 = x + pTermText.measureText("> ");
        String line = lapLines.get(lapLine);
        String vis = line.substring(0, Math.min(line.length(), (int) lapChars));
        c.drawText(vis, px0, y, pTermText);
        if (((int) (T * 2.5f) & 1) == 0 || tapShowT > 0) {
            float cw = pTermText.measureText(vis), ch = pTermText.getTextSize();
            c.drawRect(px0 + cw + 1, y - ch * 0.8f, px0 + cw + 1 + ch * 0.5f, y + ch * 0.15f, pTermText);
        }
    }

    // ───────── поза ─────────
    Pose currentPose() {
        Pose p = new Pose();
        p.eyeX = Math.round(eyeFX);
        p.eyeY = Math.round(eyeFY);
        p.glint = true;
        boolean running = curSpeed > walkSpd * 1.6f;
        float liftH = running ? 3f : 2f, L = 10f;
        for (int i = 0; i < 4; i++) {
            float off = (i == 0 || i == 2) ? 0f : 0.5f;
            float q = walkPhase / 2f + off;
            q -= (float) Math.floor(q);
            float fx, fy;
            if (q < 0.5f) { fx = (0.25f - q) * L; fy = 0; }
            else { fx = (q - 0.75f) * L; fy = -(float) Math.sin((q - 0.5f) * 2 * Math.PI) * liftH; }
            p.footX[i] = fx * moveDirX * moveAmt;
            p.footY[i] = fy * moveAmt;
        }
        double ph = walkPhase * Math.PI;
        p.bob = moveAmt > 0.5f && Math.abs(Math.sin(ph)) > 0.6 ? -1 : 0;
        float swing = (float) Math.sin(ph) * 16 * moveAmt;
        float rest = 142 + (float) Math.sin(T * 1.3) * 3;
        p.armAngL = lerp(rest + swing, 250, armFL);
        p.armAngR = lerp(rest - swing, 250, armFR);
        p.armLenL = 4.2f + 3f * armFL;
        p.armLenR = 4.2f + 3f * armFR;
        if (waveT > 0 && armFR < 0.99f && !armsUp) { p.armAngR = 255 + 22 * (float) Math.sin(T * 15); p.armLenR = 7f; }
        if (mode == Mode.LAPTOP && lap == Lap.TYPE) {
            p.armAngL = (tapShowT > 0 && tapSide == 0) ? 20 : -12; p.armLenL = 3.2f;
            p.armAngR = (tapShowT > 0 && tapSide == 1) ? 20 : -12; p.armLenR = 3.2f;
        }
        if (mode == Mode.COFFEE && coffeeShown) {
            p.prop = 1;
            p.armAngR = lerp(150, 300, coffeeSip);
            p.armLenR = lerp(4.5f, 4.8f, coffeeSip);
        }
        if (squashT > 0) p.squash = squashT > 0.07f ? 2 : 1;
        else if (lift > 0 && liftV > 0) p.squash = -1;
        else if (mode == Mode.IDLE && moveAmt < 0.1f && Math.sin(T * 2.3) > 0.75) p.squash = 1;
        if (mode == Mode.SIT) {
            for (int i = 0; i < 4; i++) { p.footX[i] = (float) Math.sin(sitT * 3.2 + (i % 2) * Math.PI) * 2.5f; p.footY[i] = 3f; }
            p.bob = 0;
        } else if (mode == Mode.DRAGGED) {
            for (int i = 0; i < 4; i++) { p.footX[i] = (float) Math.sin(T * 18 + i * 1.7) * 2f; p.footY[i] = 3f; }
            p.bob = 0;
        } else if (lift > 0) {
            for (int i = 0; i < 4; i++) { p.footX[i] = 0; p.footY[i] = -2f; }
            p.bob = 0;
        }
        if (mode == Mode.SLEEP) { p.lying = true; p.breath = Math.sin(T * 2.2) > 0.2 ? 1 : 0; }
        if (blinkT > 0) { float k = blinkT / 0.16f; p.eyeOpen = (k > 0.8f || k < 0.2f) ? 2 : 1; }
        if (happyT > 0) { p.happy = true; p.blush = true; }
        return p;
    }

    // ───────── отрисовка ─────────
    static final String[][] SPINNER = {
            {".....", ".....", "..#..", ".....", "....."},
            {".....", "..#..", ".###.", "..#..", "....."},
            {"..#..", "..#..", "##.##", "..#..", "..#.."},
            {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"},
            {"#.#.#", ".###.", "##.##", ".###.", "#.#.#"},
    };
    static final String[][] P_CODE = {
            {".##", ".#.", "#..", ".#.", ".##"}, {"##.", ".#.", "..#", ".#.", "##."}, {"..#", ".#.", "#..", ".#.", "..#"},
            {"#..", ".#.", "..#", ".#.", "#.."}, {"###", "#.#", "#.#", "#.#", "###"}, {".#.", "##.", ".#.", ".#.", "###"},
            {".#.", "...", ".#.", ".#.", "#.."},
    };
    static final String[] P_HEART = {".#.#.", "#####", "#####", ".###.", "..#.."};
    static final String[] P_Z = {"####", "..#.", ".#..", "####"};
    static final String[] P_NOTE = {".##", ".#.", ".#.", "##.", "##."};
    static final String[] P_DUST = {".#.", "###", ".#."};
    static final String[] P_STEAM = {".#", "#.", ".#"};
    static final String[] P_BUG = {"#.#.#", ".###.", "#####", ".###.", "#.#.#"};
    static final String[] P_BUG2 = {".#.#.", "####.", ".####", "####.", ".#.#."};

    void drawCrab(Canvas c) {
        if (mode == Mode.HOME) return;
        int ox = Math.round(px) - 14 * P, baseY = Math.round(py);
        int oy = baseY - 16 * P - Math.round(lift);
        if (!inside) {
            if (mode != Mode.SIT && mode != Mode.DRAGGED && mode != Mode.FALL) {
                float shrink = 1f - Math.min(0.45f, lift / (40f * U));
                float sw = 24 * P * shrink, sh = Math.max(2, 4 * P * shrink);
                c.drawOval(px - sw / 2, baseY - sh / 2, px + sw / 2, baseY + sh / 2, pShadow);
            }
            Sprite.draw(c, ox, oy, P, currentPose());
            if (lapShown) Sprite.laptop(c, ox, oy, P, lapLid, lapRise, ((int) (T * 1.5f) & 1) == 1);
        }
        int pp = Math.max(1, P - (P > 2 ? 1 : 0));
        for (Particle p : parts) {
            switch (p.kind) {
                case 0: {
                    float k = p.life / p.max;
                    Sprite.pattern(c, Sprite.pBody, p.x, p.y, pp, SPINNER[k > 0.66f ? 4 : (k > 0.33f ? 2 : 1)]);
                    break;
                }
                case 1: Sprite.pattern(c, pHeart, p.x, p.y, pp, P_HEART); break;
                case 2: Sprite.pattern(c, pZ, p.x, p.y, pp, P_Z); break;
                case 3: Sprite.pattern(c, pZ, p.x, p.y, pp, P_NOTE); break;
                case 4: Sprite.pattern(c, pDust, p.x, p.y, Math.max(1, P - 1), P_DUST); break;
                case 6: Sprite.pattern(c, Sprite.pBody, p.x, p.y, pp, P_CODE[p.var]); break;
                case 7: Sprite.pattern(c, pSteam, p.x + (float) Math.sin(p.life * 9) * P, p.y, Math.max(1, P - 1), P_STEAM); break;
            }
        }
        drawBubble(c);
        drawTerm(c);
    }

    void drawBug(Canvas c) {
        if (!bugShown) return;
        boolean f = ((int) (T * 10) & 1) == 0;
        Sprite.pattern(c, pBug, bugX, bugY, Math.max(2, P), f ? P_BUG : P_BUG2);
    }

    /** Расставить окна по экрану и перерисовать. */
    void render() {
        if (mode == Mode.HOME || inside && !houseShown) crabWin.hide();
        else {
            RectF r = new RectF(px - 16 * P, py - lift - 24 * P, px + 16 * P, py + 4 * P);
            if (inside) r.setEmpty();
            int b = Math.max(2, Math.round(2 * D));
            if (!bubbleRect.isEmpty()) { RectF br = new RectF(bubbleRect); br.inset(-2, -2); br.bottom += 3 * b; union(r, br); }
            if (!termRect.isEmpty()) { RectF tr = new RectF(termRect); tr.inset(-2, -2); tr.bottom += 3 * b; union(r, tr); }
            float lim = 40 * P;
            for (Particle p : parts) {
                if (Math.abs(p.x - px) > lim || Math.abs(p.y - py) > lim) continue;
                union(r, new RectF(p.x - 4 * P, p.y - 4 * P, p.x + 4 * P, p.y + 4 * P));
            }
            Rect ri = new Rect((int) Math.floor(r.left), (int) Math.floor(r.top), (int) Math.ceil(r.right), (int) Math.ceil(r.bottom));
            if (r.isEmpty() || !ri.intersect(screen)) crabWin.hide();
            else crabWin.place(ri.left, ri.top, ri.width(), ri.height());
        }
        if (houseShown) houseWin.place(houseX - 18 * P, houseY - 30 * P, 36 * P, 31 * P);
        else houseWin.hide();
        if (bugShown) bugWin.place((int) bugX - 6 * P, (int) bugY - 6 * P, 12 * P, 12 * P);
        else bugWin.hide();
    }

    static void union(RectF a, RectF b) {
        if (a.isEmpty()) a.set(b); else a.union(b);
    }

    void destroy() {
        clearNotes();
        crabWin.hide();
        bugWin.hide();
        houseWin.hide();
    }
}
