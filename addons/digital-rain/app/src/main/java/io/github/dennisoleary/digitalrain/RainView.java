package io.github.dennisoleary.digitalrain;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Choreographer;
import android.view.View;

import java.util.Random;

/**
 * Columns of mirrored half-width katakana and digits falling down the screen. Each frame dims the whole picture a
 * little, so the glyphs drawn earlier fade into trails behind a bright head. Drawn into one offscreen bitmap at about
 * 20 frames a second; nothing runs when the screensaver is not showing.
 */
final class RainView extends View implements Choreographer.FrameCallback {
    private static final long FRAME_NS = 50_000_000L;           // 20 fps is plenty for rain and easy on the box
    private static final String GLYPHS;

    static {
        StringBuilder b = new StringBuilder();
        for (char c = 'ｦ'; c <= 'ﾝ'; c++) b.append(c);   // half-width katakana
        b.append("0123456789Z:.=*+-<>¦");
        GLYPHS = b.toString();
    }

    private final Random random = new Random();
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fade = new Paint();
    private final Paint clear = new Paint();
    private Bitmap frame;
    private Canvas canvas;
    private float cell;
    private int columns;
    private float[] row;        // each drop's head row (drop d falls in column d % columns), fractional; negative while waiting to start
    private float[] speed;      // rows per frame
    private int[] lastRow;      // where the head was drawn, to turn it green when it moves on
    private char[] lastGlyph;
    private boolean running;
    private long lastFrame;
    private Look look;

    RainView(Context context) {
        super(context);
        glyph.setTypeface(Typeface.MONOSPACE);
        glyph.setTextAlign(Paint.Align.CENTER);
        setLook(Look.read(context));
    }

    /** Applies a new look at once, restarting the rain from an empty screen in the new colours. */
    void setLook(Look look) {
        this.look = look;
        int bg = look.palette.background;
        setBackgroundColor(bg);
        fade.setColor((bg & 0x00FFFFFF) | 0x16000000);   // a little slower fade, so trails run longer
        clear.setColor(bg);
        if (getWidth() > 0 && getHeight() > 0) onSizeChanged(getWidth(), getHeight(), 0, 0);
    }

    void start() {
        if (running) return;
        running = true;
        lastFrame = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    void stop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (w == 0 || h == 0) return;
        cell = look.cellDp * getResources().getDisplayMetrics().density;
        glyph.setTextSize(cell * 0.92f);
        frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(frame);
        canvas.drawColor(look.palette.background);
        columns = (int) Math.ceil(w / cell);
        int drops = columns * look.dropsPerColumn;
        row = new float[drops];
        speed = new float[drops];
        lastRow = new int[drops];
        lastGlyph = new char[drops];
        int rows = (int) (h / cell);
        for (int c = 0; c < drops; c++) {
            row[c] = -random.nextInt(rows * look.dropsPerColumn);   // staggered start, so the screen fills over a few seconds
            speed[c] = newSpeed();
            lastRow[c] = -1;
        }
    }

    @Override
    public void doFrame(long now) {
        if (!running) return;
        if (canvas != null && now - lastFrame >= FRAME_NS) {
            lastFrame = now;
            step();
            invalidate();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private float newSpeed() {
        return (0.35f + random.nextFloat() * 0.65f) * look.speedScale;
    }

    private void step() {
        canvas.drawRect(0, 0, frame.getWidth(), frame.getHeight(), fade);
        int rows = (int) (frame.getHeight() / cell) + 1;
        for (int c = 0; c < row.length; c++) {
            row[c] += speed[c];
            int r = (int) Math.floor(row[c]);
            if (r == lastRow[c]) continue;
            if (lastRow[c] >= 0) draw(c % columns, lastRow[c], lastGlyph[c], trail(c % columns));   // the old head joins the trail
            if (r >= rows) {
                // Off the bottom: start again from the top after a short random pause.
                row[c] = -random.nextInt(rows / 3 + 1);
                speed[c] = newSpeed();
                lastRow[c] = -1;
                continue;
            }
            if (r >= 0) {
                char g = GLYPHS.charAt(random.nextInt(GLYPHS.length()));
                draw(c % columns, r, g, look.palette.head);
                lastRow[c] = r;
                lastGlyph[c] = g;
            }
        }
        // A few glyphs in the trails change, as in the film.
        for (int i = 0; i < row.length / 6; i++) {
            int c = random.nextInt(row.length);
            int r = lastRow[c] - 1 - random.nextInt(12);
            if (r >= 0) draw(c % columns, r, GLYPHS.charAt(random.nextInt(GLYPHS.length())), trail(c % columns) & 0x99FFFFFF);
        }
    }

    /** Multi-colour palettes give each column its own colour, spread so neighbours differ. */
    private int trail(int column) {
        int[] trails = look.palette.trails;
        return trails[(column * 7) % trails.length];
    }

    private void draw(int column, int r, char g, int colour) {
        float left = column * cell;
        float top = r * cell;
        canvas.drawRect(left, top, left + cell, top + cell, clear);
        glyph.setColor(colour);
        float cx = left + cell / 2;
        canvas.save();
        canvas.scale(-1, 1, cx, 0);   // mirrored, like the film's glyphs
        canvas.drawText(String.valueOf(g), cx, top + cell * 0.85f, glyph);
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (frame != null) c.drawBitmap(frame, 0, 0, null);
    }
}
