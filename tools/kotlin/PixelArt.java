package com.mandarin.bcu;

import java.util.List;
import java.util.Random;

/** 냥시뮬의 진짜 그림을 픽셀 그림으로 바꾸고 화면을 꾸밈. 안드로이드에 기대지 않는 계산만 모음 */
public final class PixelArt {
    private PixelArt() {}

    public static final int INK = 0xFF1B1418;

    /** 색 점들의 판 */
    public static final class Px {
        public final int w, h;
        public final int[] d;

        public Px(int w, int h) {
            this(w, h, new int[w * h]);
        }

        public Px(int w, int h, int[] d) {
            this.w = w;
            this.h = h;
            this.d = d;
        }

        public Px copy() {
            return new Px(w, h, d.clone());
        }
    }

    /** 냥시뮬 자료를 그려 주는 쪽 (안드로이드 또는 시험용 컴퓨터) */
    public interface Source {
        /** 캐릭터의 걷는 모습. k는 0부터 1 사이의 걸음 위치. 발은 아래쪽 가운데. scale 1이 게임 크기 */
        Px walker(int who, float k, int w, int h, float scale);

        /** 배경. ground는 땅이 시작되는 높이 */
        Px back(int id, int w, int h, int ground);

        /** 적 성 그림 */
        Px castle(int id);

        /** 냥코성 그림 */
        Px base();

        int count();
    }

    // ---- 기본 도구

    private static int lum(int c) {
        return ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10;
    }

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    private static int mix(int a, int b, float k) {
        return rgb(Math.round((a >> 16 & 255) * (1 - k) + (b >> 16 & 255) * k), Math.round((a >> 8 & 255) * (1 - k) + (b >> 8 & 255) * k),
                Math.round((a & 255) * (1 - k) + (b & 255) * k));
    }

    /** 색을 몇 단계로 묶어 픽셀 그림다운 색으로 만듦 */
    private static int snap(int c, int step) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        if (r > 232 && g > 232 && b > 232)
            return 0xFFFFFFFF;
        return rgb((r + step / 2) / step * step, (g + step / 2) / step * step, (b + step / 2) / step * step);
    }

    /** 캐릭터를 작게 줄임. 검은 선은 뭉개지지 않게 살리고, 끊긴 테두리는 이어 줌 */
    public static Px sprite(Px s, int w, int h) {
        Px o = new Px(w, h);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int x0 = x * s.w / w, x1 = Math.max(x0 + 1, (x + 1) * s.w / w), y0 = y * s.h / h, y1 = Math.max(y0 + 1, (y + 1) * s.h / h);
                int n = 0, dark = 0, light = 0, r = 0, g = 0, b = 0;
                float cover = 0;
                for (int j = y0; j < y1; j++)
                    for (int i = x0; i < x1; i++) {
                        int c = s.d[j * s.w + i], a = c >>> 24;
                        n++;
                        cover += a / 255f;
                        if (a < 100)
                            continue;
                        if (lum(c) < 80)
                            dark++;
                        else {
                            light++;
                            r += c >> 16 & 255;
                            g += c >> 8 & 255;
                            b += c & 255;
                        }
                    }
                if (cover / n < 0.45f)
                    continue;
                o.d[y * w + x] = dark * 100 >= (dark + light) * 46 || light == 0 ? INK : snap(rgb(r / light, g / light, b / light), 24);
            }
        // 바깥 테두리
        int[] d = o.d.clone();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = o.d[y * w + x];
                if (c == 0 || c == INK)
                    continue;
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1 || o.d[y * w + x - 1] == 0 || o.d[y * w + x + 1] == 0 || o.d[(y - 1) * w + x] == 0 || o.d[(y + 1) * w + x] == 0;
                if (edge)
                    d[y * w + x] = INK;
            }
        return new Px(w, h, d);
    }

    private static final int[] BAYER = { 0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5 };

    /** 배경을 줄이고 바둑판 무늬로 색을 섞음 */
    public static Px scene(Px s, int w, int h, int step) {
        Px o = new Px(w, h);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int x0 = x * s.w / w, x1 = Math.max(x0 + 1, (x + 1) * s.w / w), y0 = y * s.h / h, y1 = Math.max(y0 + 1, (y + 1) * s.h / h);
                int n = 0, r = 0, g = 0, b = 0;
                for (int j = y0; j < y1; j++)
                    for (int i = x0; i < x1; i++) {
                        int c = s.d[j * s.w + i];
                        n++;
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                    }
                int t = (BAYER[(y & 3) * 4 + (x & 3)] * 2 - 15) * step / 40;
                o.d[y * w + x] = rgb((r / n + t + step / 2) / step * step, (g / n + t + step / 2) / step * step, (b / n + t + step / 2) / step * step);
            }
        return o;
    }

    /** 밝기만 남기고 금빛으로 물들임. ramp는 어두운 색부터 */
    public static Px tone(Px s, int... ramp) {
        Px o = new Px(s.w, s.h);
        for (int i = 0; i < s.d.length; i++) {
            if (s.d[i] == 0)
                continue;
            int l = lum(s.d[i]);
            int k = Math.min(ramp.length - 1, l * ramp.length / 256);
            o.d[i] = s.d[i] == INK ? ramp[0] : ramp[k];
        }
        return o;
    }

    public static void put(Px to, Px s, int x, int y, boolean flip) {
        for (int j = Math.max(0, -y); j < s.h && y + j < to.h; j++)
            for (int i = 0; i < s.w; i++) {
                int c = s.d[j * s.w + (flip ? s.w - 1 - i : i)], X = x + i;
                if (c != 0 && X >= 0 && X < to.w)
                    to.d[(y + j) * to.w + X] = c;
            }
    }

    /** 투명한 가장자리를 잘라냄 */
    public static Px trim(Px s) {
        int a = s.w, b = s.h, c = -1, d = -1;
        for (int y = 0; y < s.h; y++)
            for (int x = 0; x < s.w; x++)
                if (s.d[y * s.w + x] >>> 24 > 60) {
                    a = Math.min(a, x);
                    b = Math.min(b, y);
                    c = Math.max(c, x);
                    d = Math.max(d, y);
                }
        if (c < 0)
            return new Px(1, 1);
        Px o = new Px(c - a + 1, d - b + 1);
        for (int y = 0; y < o.h; y++)
            System.arraycopy(s.d, (y + b) * s.w + a, o.d, y * o.w, o.w);
        return o;
    }

    /** 뭉게구름. 동그라미를 뒤에서 앞으로 겹쳐 그려 볼록볼록하게 보임 */
    private static Px cloud(int w, int h, int seed, int line, int shade, int fill, int light) {
        Random r = new Random(seed);
        Px o = new Px(w, h);
        for (int row = 0; row < 3; row++) {
            int n = 5 + row * 2;
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5f + (r.nextFloat() - 0.5f) * 0.4f) / n, up = (float) Math.sin(k * Math.PI);
                float cr = h * (0.21f - row * 0.03f) * (0.8f + r.nextFloat() * 0.45f);
                float cx = cr + k * (w - 2 * cr), cy = h * (0.98f - (2 - row) * 0.24f * up - 0.12f) + (1 - up) * h * 0.1f;
                for (int y = Math.max(0, (int) (cy - cr - 2)); y < Math.min(h, cy + cr + 2); y++)
                    for (int x = Math.max(0, (int) (cx - cr - 2)); x < Math.min(w, cx + cr + 2); x++) {
                        float d = (float) Math.hypot(x - cx, y - cy), m = (x - cx) * -0.5f + (y - cy) * -0.85f;
                        if (d > cr)
                            continue;
                        boolean dots = ((x + y) & 1) == 0;
                        int c = d > cr - 1.2f ? line : m > cr * 0.5f ? light : m > cr * 0.36f ? (dots ? light : fill) : m < -cr * 0.45f ? shade : m < -cr * 0.25f ? (dots ? shade : fill) : fill;
                        // 앞 동그라미의 아래쪽 선은 그리지 않아 하나로 이어짐
                        if (c == line && y > cy + cr * 0.1f)
                            c = o.d[y * w + x] == 0 ? line : shade;
                        o.d[y * w + x] = c;
                    }
            }
        }
        for (int y = h * 4 / 5; y < h; y++)
            for (int x = w / 14; x < w - w / 14; x++)
                if (o.d[y * w + x] == 0)
                    o.d[y * w + x] = shade;
        return o;
    }

    // ---- 화면

    /** 한 장면. frame을 부를 때마다 지금 모습을 out에 그림 */
    public abstract static class Scene {
        public final int w, h;
        public final Px out;

        /** 크기의 기준. 세로로 긴 화면에서는 너비에 맞춤 */
        final int z;

        Scene(int w, int h) {
            this.w = w;
            this.h = h;
            z = Math.min(h, w * 3 / 4);
            out = new Px(w, h);
        }

        public abstract void frame(float t);

        public abstract void add(Source s, int i);
    }

    private static final int STEPS = 8;

    /** 걷는 모습 여러 장. 모두 같은 크기, 발은 아래쪽 가운데. 칸을 넘는 큰 캐릭터는 통째로 줄임 */
    private static Px[] walk(Source s, int who, int size, float scale) {
        Px[] ans = new Px[STEPS];
        int k = 4, w = size * 2, h = size * 3 / 2;
        for (int n = 0; n < 8; n++) {
            boolean over = false;
            for (int i = 0; i < 4 && !over; i++) {
                Px p = s.walker(who, i / 4f, w, h, scale);
                for (int x = 0; x < w && !over; x++)
                    over = p.d[x] >>> 24 > 60 || p.d[w + x] >>> 24 > 60;
                for (int y = 0; y < h && !over; y++)
                    over = p.d[y * w] >>> 24 > 60 || p.d[y * w + w - 1] >>> 24 > 60;
            }
            if (!over)
                break;
            scale *= 0.85f;
        }
        for (int i = 0; i < STEPS; i++)
            ans[i] = sprite(s.walker(who, i * 1f / STEPS, w * k, h * k, scale * k), w, h);
        return ans;
    }

    /** 시작 화면: 노을 산, 금빛 성, 구름, 줄지어 선 캐릭터들, 제목 */
    public static final class Title extends Scene {
        private final Px back, title, cloudL, cloudR;
        private final float[] ray;
        private final List<Px[]> small = new java.util.concurrent.CopyOnWriteArrayList<>(), mid = new java.util.concurrent.CopyOnWriteArrayList<>(), big = new java.util.concurrent.CopyOnWriteArrayList<>();

        public Title(Source s, int w, int h, Px title) {
            super(w, h);
            this.title = title;
            back = scene(s.back(154, w * 2, h * 2, h * 2 * 62 / 100), w, h, 20);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    // 위는 진한 주황, 아래는 밝은 노랑
                    float k = Math.min(1, y / (h * 0.62f));
                    int warm = mix(0xFFF0641A, 0xFFFFCB48, k);
                    back.d[i] = snap(mix(back.d[i], warm, y < h * 0.6f ? 0.5f : 0.25f), 12);
                }
            int[] far = { 0xFFB85A10, 0xFFD67A18, 0xFFE8982A, 0xFFF4B23E, 0xFFFFCB58 };
            int[] near = { 0xFF7A3208, 0xFFA8500C, 0xFFD27C16, 0xFFF0A426, 0xFFFFC840, 0xFFFFE680 };
            int[][] at = { { 14, 0, 5 }, { 13, 26, 4 }, { 3, 13, 6 }, { 10, 100, 5 }, { 16, 74, 4 }, { 15, 87, 6 } };
            for (int layer = 0; layer < 2; layer++)
                for (int i = 0; i < at.length; i++) {
                    if ((i % 3 == 2) != (layer == 1))
                        continue;
                    Px c = trim(s.castle(at[i][0]));
                    int ch = z * (layer == 1 ? 52 : 46) / 100, cw = Math.max(1, c.w * ch / c.h);
                    Px p = tone(sprite(c, cw, ch), layer == 1 ? near : far);
                    int x = (w - cw) * at[i][1] / 100;
                    if (layer == 1)
                        x = i < 3 ? w * 10 / 100 : w * 90 / 100 - cw;
                    put(back, p, x, h - z * 26 / 100 - ch, i >= 3);
                }
            ray = new float[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    ray[y * w + x] = (float) (Math.atan2(y - h * 0.24, x - w * 0.5) / (Math.PI * 2) + 1);
            cloudL = cloud(w * 30 / 100, z * 27 / 100, 4, 0xFF3B7C96, 0xFF8CCBDB, 0xFFC4EBF2, 0xFFFFFFFF);
            cloudR = cloud(w * 30 / 100, z * 27 / 100, 11, 0xFF3B7C96, 0xFF8CCBDB, 0xFFC4EBF2, 0xFFFFFFFF);
        }

        /** 캐릭터 하나를 더함. 하나씩 더해서 배경이 먼저 보이게 함 */
        @Override
        public void add(Source s, int i) {
            Px[] a = walk(s, i, z * 13 / 100, z / 900f), b = walk(s, i, z * 17 / 100, z / 700f), c = walk(s, i, z * 22 / 100, z / 540f);
            small.add(a);
            mid.add(b);
            big.add(c);
        }

        private void row(List<Px[]> all, int y, int gap, int shift, float t, int seed) {
            if (all.isEmpty())
                return;
            int n = w / gap + 3;
            for (int i = 0; i < n; i++) {
                int id = i + seed * 7;
                // 고양이가 줄을 맞춰 서고 사이사이에 다른 캐릭터가 섞임
                Px[] f = all.get(id % 3 == 1 && all.size() > 1 ? 1 + (id / 3) % (all.size() - 1) : 0);
                float beat = t * 1.6f + (id * 37 % 10) * 0.1f;
                int hop = (int) (Math.max(0, Math.sin(beat * Math.PI)) * gap * 0.1f);
                Px p = f[(int) (beat * 4) % STEPS];
                put(out, p, i * gap - shift - p.w / 2, y - p.h - hop, i < n / 2);
            }
        }

        @Override
        public void frame(float t) {
            float turn = t * 0.012f;
            int top = h * 62 / 100;
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int i = y * w + x, c = back.d[i];
                    if (y < top && c >>> 24 != 0 && ((int) ((ray[i] + turn) * 28) & 1) == 0)
                        c = mix(c, 0xFFFFF0B0, 0.2f);
                    out.d[i] = c;
                }
            int drift = Math.round((float) Math.sin(t * 0.5f) * 2);
            put(out, cloudL, -w * 7 / 100 + drift, h - z * 20 / 100 - cloudL.h, false);
            put(out, cloudR, w * 77 / 100 - drift, h - z * 20 / 100 - cloudR.h, false);
            int g = z * 11 / 100;
            row(small, h - z * 19 / 100, g, g / 2, t, 1);
            row(mid, h - z * 10 / 100, z * 14 / 100, 0, t, 2);
            row(big, h + z * 3 / 100, z * 18 / 100, z * 9 / 100, t, 3);
            put(out, title, (w - title.w) / 2, h * 5 / 100 + Math.round((float) Math.sin(t * 1.8f)), false);
        }
    }

    /** 자료를 읽는 동안 보이는 화면. 햇살과 제목만 있어서 자료가 없어도 그릴 수 있음 */
    public static final class Splash extends Scene {
        private final Px title;
        private final float[] ray;
        private final int[] back;

        public Splash(int w, int h, Px title) {
            super(w, h);
            this.title = title;
            ray = new float[w * h];
            back = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int i = y * w + x, d = (BAYER[(y & 3) * 4 + (x & 3)] - 8) * h / 120;
                    ray[i] = (float) (Math.atan2(y - h * 0.4, x - w * 0.5) / (Math.PI * 2) + 1);
                    // 띠 모양으로 색이 바뀌는 노을
                    float k = Math.max(0, Math.min(8, (y + d) * 9 / h)) / 8f;
                    back[i] = mix(0xFFF26A1E, 0xFFFFD250, k);
                }
        }

        @Override
        public void add(Source s, int i) {}

        @Override
        public void frame(float t) {
            for (int i = 0; i < back.length; i++)
                out.d[i] = ((int) ((ray[i] + t * 0.02f) * 28) & 1) == 0 ? mix(back[i], 0xFFFFF3B8, 0.24f) : back[i];
            put(out, title, (w - title.w) / 2, h * 40 / 100 - title.h / 2 + Math.round((float) Math.sin(t * 2.2f) * 2), false);
        }
    }

    /** 메뉴 화면: 진짜 전투 배경, 냥코성, 성 앞을 걷는 편성 */
    public static final class Menu extends Scene {
        private final Px back;
        private final List<Px[]> cats = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final float[] x, speed;
        private final int[] dir, low;
        private final float left, right;
        private final int ground;
        private float last = -1;

        public Menu(Source s, int w, int h, int bg, float left, int groundPercent) {
            super(w, h);
            ground = h * groundPercent / 100;
            back = scene(s.back(bg, w * 2, h * 2, ground * 2 + h * 36 / 100), w, h, 16);
            Px b = trim(s.base());
            int bh = z * 47 / 100, bw = b.w * bh / b.h;
            put(back, sprite(b, bw, bh), w * 97 / 100 - bw, ground - bh + 2, false);
            this.left = w * left;
            right = w * 97 / 100f - bw - z * 6 / 100f;
            int n = Math.min(6, s.count());
            x = new float[n];
            speed = new float[n];
            dir = new int[n];
            low = new int[n];
            for (int i = 0; i < n; i++) {
                x[i] = this.left + (right - this.left) * (i + 0.5f) / n;
                speed[i] = w * (0.018f + (i * 7 % 5) * 0.004f);
                dir[i] = i % 3 == 2 ? 1 : -1;
                low[i] = (i * 3 % 5) * Math.max(1, h / 90);
            }
        }

        @Override
        public void add(Source s, int i) {
            if (i < x.length)
                cats.add(walk(s, i, z * 19 / 100, z / 640f));
        }

        @Override
        public void frame(float t) {
            float dt = last < 0 ? 0 : Math.min(0.2f, t - last);
            last = t;
            System.arraycopy(back.d, 0, out.d, 0, back.d.length);
            for (int l = 0; l < 5; l++)
                for (int i = 0; i < cats.size(); i++) {
                    if (low[i] != l * Math.max(1, h / 90))
                        continue;
                    x[i] += dir[i] * speed[i] * dt;
                    if (x[i] < left)
                        dir[i] = 1;
                    if (x[i] > right)
                        dir[i] = -1;
                    Px p = cats.get(i)[(int) (t * 7 + i * 3) % STEPS];
                    int y = ground + 3 + low[i];
                    put(out, p, (int) x[i] - p.w / 2, y - p.h, dir[i] > 0);
                }
        }
    }
}
