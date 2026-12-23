package com.mandarin.bcu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import common.util.anim.AnimCE;
import common.util.anim.AnimU.UType;
import common.util.anim.MaAnim;
import common.util.anim.MaModel;
import common.util.anim.PadMotion;

/** 걷기, 공격, 넉백 같은 동작을 글로 적은 코드로 만듦. 미리 만든 동작도 AI가 만든 동작도 같은 코드를 씀. 화면과 상관없음 */
public final class PadMove {
    private PadMove() {}

    private static final String BODY = "온몸";

    /** 줄에 적을 수 있는 값. 거리는 캐릭터 키의 %, 기울기는 도 */
    private static final String[] NAMES = { "앞", "위", "기울기", "크기", "가로", "세로", "보임" };
    private static final float[] ZERO = { 0, 0, 0, 100, 100, 100, 100 };
    private static final float[] MIN = { -1000, -1000, -3600, 1, -1000, -1000, 0 }, MAX = { 1000, 1000, 3600, 1000, 1000, 1000, 100 };

    public static final UType[] TYPES = { UType.WALK, UType.IDLE, UType.ATK, UType.HB, UType.BURROW_DOWN, UType.BURROW_MOVE, UType.BURROW_UP };
    public static final String[] TYPE_NAMES = { "걷기", "대기", "공격", "넉백", "땅속으로", "땅속 이동", "땅 위로" };

    public static String nameOf(UType t) {
        return TYPE_NAMES[Arrays.asList(TYPES).indexOf(t)];
    }

    // ---- 몸 전체를 움직이는 축

    /** 온몸 부위 번호. 아직 없으면 -1 */
    public static int body(AnimCE a) {
        MaModel mm = a.mamodel;
        for (int i = 1; i < mm.n; i++)
            if (BODY.equals(mm.strs0[i]) && mm.parts[i][0] == 0 && mm.parts[i][1] < 0)
                return i;
        return -1;
    }

    /** 발밑을 중심으로 온몸을 움직이는 보이지 않는 부위를 끼워 넣음. 모습은 그대로 */
    private static int addBody(AnimCE a) {
        int b = body(a);
        if (b > 0)
            return b;
        MaModel mm = a.mamodel;
        int n = mm.n;
        float[] foot = { mm.parts[0][6], mm.parts[0][7] };
        if (mm.confs.length > 0) {
            int[] c = mm.confs[0];
            for (int k = 0; k < 2; k++) {
                float size = mm.parts[0][8 + k], by = size;
                if (c[0] > 0 && c[0] < n) {
                    by = Math.abs(mm.parts[c[0]][8 + k]);
                    for (int i = mm.parts[c[0]][0], s = 0; i >= 0 && s < 200; i = mm.parts[i][0], s++)
                        by *= Math.signum(mm.parts[i][8 + k]);
                }
                foot[k] -= size == 0 ? 0 : by * c[2 + k] / size;
            }
        }
        int x = Math.round(foot[0]), y = Math.round(foot[1]);
        mm.parts = Arrays.copyOf(mm.parts, n + 1);
        mm.strs0 = Arrays.copyOf(mm.strs0, n + 1);
        for (int i = 1; i < n; i++)
            if (mm.parts[i][0] == 0) {
                mm.parts[i][0] = n;
                mm.parts[i][4] += x;
                mm.parts[i][5] += y;
            }
        mm.parts[n] = new int[] { 0, -1, 0, 0, -x, -y, 0, 0, mm.ints[0], mm.ints[0], 0, mm.ints[2], 0, 0 };
        mm.strs0[n] = BODY;
        mm.n = n + 1;
        PadMotion.rootTo(a, n);
        return n;
    }

    // ---- 코드 읽기

    public static final class Move {
        public int length = -1;
        public boolean keep = true, soft = true, middle;
        public String error = "";
        public int bad = -1;
        /** 부위 번호(온몸은 -1) -> 값 종류 -> 프레임 -> 값 */
        final Map<Integer, TreeMap<Integer, TreeMap<Integer, Float>>> keys = new LinkedHashMap<>();

        private void err(int line, String s) {
            if (bad < 0)
                bad = line;
            error += (error.isEmpty() ? "" : "\n") + (line + 1) + "번째 줄: " + s;
        }
    }

    private static final Pattern KEY = Pattern.compile("(온몸|부위([0-9]{1,4}))@([0-9.]{1,7})(초)?"), VALUE = Pattern.compile("(앞|뒤|위|아래|기울기|크기|가로|세로|보임)(-?[0-9]*\\.?[0-9]+)(도|%)?");

    public static Move read(String text, int parts) {
        Move r = new Move();
        String[] ls = text.split("\n", -1);
        int last = 0;
        for (int i = 0; i < ls.length; i++) {
            String s = PadCode.bare(ls[i]);
            if (s.isEmpty() || s.startsWith("```") || s.startsWith("==="))
                continue;
            int e = s.indexOf('=');
            if (e < 1) {
                r.err(i, "'온몸 10 = 앞 20, 기울기 15' 모양으로 적어 주세요");
                continue;
            }
            String left = s.substring(0, e).trim(), k = left.replaceAll("\\s+", ""), v = s.substring(e + 1).trim();
            if (k.equals("길이")) {
                String t = v.replaceAll("\\s|프레임", "");
                try {
                    r.length = Math.round(t.endsWith("초") ? Float.parseFloat(t.replace("초", "")) * 30 : Float.parseFloat(t));
                } catch (NumberFormatException x) {
                    r.length = -1;
                }
                if (r.length < 2 || r.length > 3000) {
                    r.err(i, "길이는 2부터 3000까지예요");
                    r.length = 2;
                }
            } else if (k.equals("원래동작")) {
                if (!v.equals("유지") && !v.equals("멈춤"))
                    r.err(i, "유지 또는 멈춤으로 적어 주세요");
                r.keep = !v.equals("멈춤");
            } else if (k.equals("이어지기")) {
                if (!v.equals("부드럽게") && !v.equals("똑바로"))
                    r.err(i, "부드럽게 또는 똑바로로 적어 주세요");
                r.soft = !v.equals("똑바로");
            } else if (k.equals("중심")) {
                if (!v.equals("발") && !v.equals("가운데"))
                    r.err(i, "발 또는 가운데로 적어 주세요");
                r.middle = v.equals("가운데");
            } else {
                Matcher m = KEY.matcher(left.replaceAll("^(온몸|부위\\s*[0-9]+)\\s+", "$1@").replaceAll("\\s+", "").replace("프레임", ""));
                if (!m.matches()) {
                    r.err(i, "'" + left + "'은(는) 모르는 이름이에요. '온몸 10' 또는 '부위 3 10'처럼 적어 주세요");
                    continue;
                }
                int part = m.group(2) == null ? -1 : Integer.parseInt(m.group(2));
                if (part == 0 || part >= parts) {
                    r.err(i, part + "번 부위는 없어요");
                    continue;
                }
                int f;
                try {
                    f = Math.round(Float.parseFloat(m.group(3)) * (m.group(4) == null ? 1 : 30));
                } catch (NumberFormatException x) {
                    r.err(i, "프레임 번호가 필요해요");
                    continue;
                }
                last = Math.max(last, f);
                if (r.length > 0 && f > r.length)
                    r.err(i, "길이(" + r.length + ")보다 뒤예요");
                for (String x : v.split(",")) {
                    if (x.trim().isEmpty())
                        continue;
                    Matcher w = VALUE.matcher(x.replaceAll("\\s+", ""));
                    if (!w.matches()) {
                        r.err(i, "'" + x.trim() + "'을(를) 읽지 못했어요. 앞, 위, 기울기, 크기, 가로, 세로, 보임을 쓸 수 있어요");
                        continue;
                    }
                    String n = w.group(1);
                    float q = Float.parseFloat(w.group(2));
                    if (n.equals("뒤") || n.equals("아래")) {
                        n = n.equals("뒤") ? "앞" : "위";
                        q = -q;
                    }
                    int c = Arrays.asList(NAMES).indexOf(n);
                    if (q < MIN[c] || q > MAX[c]) {
                        r.err(i, n + "은(는) " + (int) MIN[c] + "부터 " + (int) MAX[c] + "까지예요");
                        continue;
                    }
                    r.keys.computeIfAbsent(part, z -> new TreeMap<>()).computeIfAbsent(c, z -> new TreeMap<>()).put(f, q);
                }
            }
        }
        if (r.error.isEmpty() && r.keys.isEmpty())
            r.err(0, "'온몸 10 = 앞 20'처럼 움직임을 하나는 적어 주세요");
        if (r.length < 0)
            r.length = Math.max(2, last);
        return r;
    }

    /** f 프레임의 값. 첫 키 앞은 원래 자리에서 시작하고 마지막 키 뒤는 그대로 멈춤 */
    private static float at(TreeMap<Integer, Float> ks, float zero, int f, boolean soft) {
        Map.Entry<Integer, Float> a = ks.floorEntry(f), b = ks.ceilingEntry(f);
        if (b == null)
            return a.getValue();
        int f0 = a == null ? 0 : a.getKey();
        float v0 = a == null ? zero : a.getValue();
        if (b.getKey() == f0)
            return b.getValue();
        float t = (f - f0) * 1f / (b.getKey() - f0);
        if (soft)
            t = t * t * (3 - 2 * t);
        return v0 + (b.getValue() - v0) * t;
    }

    // ---- 캐릭터에 넣기

    /** height: 캐릭터가 화면에서 보이는 키(배율 1). ally면 왼쪽을 봄 */
    public static void apply(AnimCE a, UType type, Move m, float height, boolean ally) {
        a.check();
        MaAnim ma = PadMotion.motion(a, type);
        if (ma == null)
            throw new IllegalStateException("이 캐릭터에는 없는 동작이에요");
        int b = addBody(a), dir = ally ? -1 : 1;
        MaModel mm = a.mamodel;
        clear(a, type);
        if (!m.keep)
            PadMotion.still(a, ma, b);
        PadMotion.fitLength(a, ma, b, m.length);
        int n = ma.max + 1;
        for (Map.Entry<Integer, TreeMap<Integer, TreeMap<Integer, Float>>> e : m.keys.entrySet()) {
            int part = e.getKey() < 0 ? b : e.getKey();
            TreeMap<Integer, TreeMap<Integer, Float>> ks = e.getValue();
            float[][] v = new float[NAMES.length][];
            for (int c : ks.keySet()) {
                v[c] = new float[n];
                for (int f = 0; f < n; f++)
                    v[c][f] = at(ks.get(c), ZERO[c], f, m.soft);
            }
            double[] w = PadMotion.world(mm, mm.parts[part][0]);
            double kx = dir * height / 100 / (w[0] == 0 ? 1 : w[0]), ky = -height / 100 / (w[1] == 0 ? 1 : w[1]);
            boolean spin = part == b && m.middle && (v[2] != null || v[3] != null || v[4] != null || v[5] != null);
            int[] x = v[0] == null && !spin ? null : new int[n], y = v[1] == null && !spin ? null : new int[n];
            for (int f = 0; f < n; f++) {
                double px = v[0] == null ? 0 : v[0][f], py = v[1] == null ? 0 : v[1][f];
                if (spin) {
                    // 몸 가운데(키의 절반)가 제자리에 있도록 발밑 축을 옮김
                    double t = v[2] == null ? 0 : Math.toRadians(v[2][f]), s = (v[3] == null ? 1 : v[3][f] / 100) * (v[5] == null ? 1 : v[5][f] / 100);
                    px -= Math.sin(t) * 50 * s;
                    py += 50 - Math.cos(t) * 50 * s;
                }
                if (x != null)
                    x[f] = (int) Math.round(px * kx);
                if (y != null)
                    y[f] = (int) Math.round(py * ky);
            }
            put(a, ma, part, 4, x);
            put(a, ma, part, 5, y);
            if (v[2] != null)
                put(a, ma, part, 11, scale(v[2], dir * mm.ints[1] / 360f));
            // 크기, 가로, 세로를 함께 쓰면 곱해서 두 줄로 적음
            if (v[4] != null || v[5] != null)
                for (int k = 0; k < 2; k++) {
                    float[] z = v[4 + k], q = new float[n];
                    for (int f = 0; f < n; f++)
                        q[f] = (z == null ? 100 : z[f]) * (v[3] == null ? 100 : v[3][f]) / 100;
                    put(a, ma, part, 9 + k, scale(q, mm.ints[0] / 100f));
                }
            else if (v[3] != null)
                put(a, ma, part, 8, scale(v[3], mm.ints[0] / 100f));
            if (v[6] != null)
                put(a, ma, part, 12, scale(v[6], mm.ints[2] / 100f));
        }
        ma.validate();
    }

    private static void put(AnimCE a, MaAnim ma, int part, int m, int[] vs) {
        if (vs != null)
            PadMotion.setTrack(a, ma, part, m, vs);
    }

    private static int[] scale(float[] v, float k) {
        int[] ans = new int[v.length];
        for (int i = 0; i < v.length; i++)
            ans[i] = Math.round(v[i] * k);
        return ans;
    }

    /** 온몸에 넣은 움직임만 뺌. 부위의 원래 동작은 그대로 */
    public static void clear(AnimCE a, UType type) {
        MaAnim ma = PadMotion.motion(a, type);
        int b = body(a);
        if (ma != null && b > 0)
            for (int m : new int[] { 4, 5, 8, 9, 10, 11, 12 })
                PadMotion.setTrack(a, ma, b, m, null);
    }

    // ---- 미리 만든 동작

    /** 고를 수 있는 동작 하나. 코드는 {길이, 맞는 순간, 세기}에 맞춰 만들어짐 */
    public static final class Ready {
        public final String name, about;
        private final String code;

        Ready(String name, String about, String code) {
            this.name = name;
            this.about = about;
            this.code = code;
        }

        /** 코드 안의 {h*0.5}는 맞는 순간, {n*0.5}는 길이, 값 뒤의 !는 세기를 곱함 */
        public String code(int n, int h, float power) {
            Matcher m = Pattern.compile("\\{([hn])(\\*[0-9.]+)?([+-][0-9]+)?\\}").matcher(code);
            StringBuffer b = new StringBuffer();
            while (m.find()) {
                double f = (m.group(1).equals("h") ? h : n) * (m.group(2) == null ? 1 : Double.parseDouble(m.group(2).substring(1))) + (m.group(3) == null ? 0 : Integer.parseInt(m.group(3)));
                m.appendReplacement(b, "" + Math.max(0, Math.min(n, Math.round(f))));
            }
            m.appendTail(b);
            m = Pattern.compile("(-?[0-9]+)!").matcher(b.toString());
            b = new StringBuffer();
            while (m.find())
                m.appendReplacement(b, "" + Math.round(Integer.parseInt(m.group(1)) * power));
            m.appendTail(b);
            m = Pattern.compile("(-?[0-9]+)\\^").matcher(b.toString());
            b = new StringBuffer();
            while (m.find())
                m.appendReplacement(b, "" + Math.max(20, Math.round(100 + (Integer.parseInt(m.group(1)) - 100) * power)));
            m.appendTail(b);
            return "길이 = " + n + "\n" + b;
        }
    }

    private static final Ready[] WALK = {
            new Ready("콩콩 뛰기", "작게 뛰면서 걸어요", "온몸 0 = 위 0, 세로 92^\n온몸 {n*0.25} = 위 14!, 세로 104^\n온몸 {n*0.5} = 위 0, 세로 92^\n온몸 {n*0.75} = 위 14!, 세로 104^\n온몸 {n} = 위 0, 세로 92^\n"),
            new Ready("뒤뚱뒤뚱", "펭귄처럼 흔들려요", "온몸 0 = 기울기 0\n온몸 {n*0.25} = 기울기 10!, 위 3!\n온몸 {n*0.5} = 기울기 0, 위 0\n온몸 {n*0.75} = 기울기 -10!, 위 3!\n온몸 {n} = 기울기 0, 위 0\n"),
            new Ready("달리기", "몸을 숙이고 빠르게", "온몸 0 = 기울기 14!, 위 0\n온몸 {n*0.25} = 기울기 18!, 위 8!\n온몸 {n*0.5} = 기울기 14!, 위 0\n온몸 {n*0.75} = 기울기 18!, 위 8!\n온몸 {n} = 기울기 14!, 위 0\n"),
            new Ready("둥실둥실", "떠서 다녀요", "온몸 0 = 위 18!\n온몸 {n*0.5} = 위 32!, 기울기 4!\n온몸 {n} = 위 18!, 기울기 0\n"),
            new Ready("꿈틀꿈틀", "애벌레처럼 늘었다 줄어요", "온몸 0 = 가로 100, 세로 100\n온몸 {n*0.5} = 가로 128^, 세로 80^\n온몸 {n} = 가로 100, 세로 100\n"),
            new Ready("데굴데굴", "앞으로 굴러요", "중심 = 가운데\n이어지기 = 똑바로\n온몸 0 = 기울기 0\n온몸 {n} = 기울기 360\n") };

    private static final Ready[] IDLE = {
            new Ready("숨쉬기", "천천히 부풀었다 줄어요", "온몸 0 = 세로 100, 가로 100\n온몸 {n*0.5} = 세로 105^, 가로 98^\n온몸 {n} = 세로 100, 가로 100\n"),
            new Ready("흔들흔들", "양옆으로 흔들려요", "온몸 0 = 기울기 0\n온몸 {n*0.25} = 기울기 6!\n온몸 {n*0.75} = 기울기 -6!\n온몸 {n} = 기울기 0\n"),
            new Ready("콩콩", "신나서 뛰어요", "온몸 0 = 위 0, 세로 90^\n온몸 {n*0.5} = 위 18!, 세로 104^\n온몸 {n} = 위 0, 세로 90^\n"),
            new Ready("부들부들", "화가 나서 떨어요", "이어지기 = 똑바로\n온몸 0 = 앞 0\n온몸 {n*0.1} = 앞 2!\n온몸 {n*0.2} = 앞 -2!\n온몸 {n*0.3} = 앞 2!\n온몸 {n*0.4} = 앞 -2!\n온몸 {n*0.5} = 앞 2!\n온몸 {n*0.6} = 앞 -2!\n온몸 {n*0.7} = 앞 2!\n온몸 {n*0.8} = 앞 -2!\n온몸 {n*0.9} = 앞 2!\n온몸 {n} = 앞 0\n"),
            new Ready("둥실둥실", "떠 있어요", "온몸 0 = 위 18!\n온몸 {n*0.5} = 위 30!\n온몸 {n} = 위 18!\n") };

    private static final Ready[] HIT = {
            new Ready("박치기", "뒤로 젖혔다가 머리로 들이받아요", "온몸 0 = 앞 0, 기울기 0\n온몸 {h*0.6} = 앞 -14!, 기울기 -14!\n온몸 {h} = 앞 38!, 기울기 24!\n온몸 {h+4} = 앞 34!, 기울기 20!\n온몸 {n} = 앞 0, 기울기 0\n"),
            new Ready("점프해서 찍기", "높이 뛰어올라 내려찍어요", "온몸 0 = 위 0, 세로 100, 가로 100\n온몸 {h*0.3} = 위 0, 세로 78^, 가로 115^\n온몸 {h*0.7} = 위 70!, 앞 18!, 세로 110^, 가로 94^\n온몸 {h} = 위 0, 앞 34!, 세로 70^, 가로 125^\n온몸 {h+5} = 위 0, 앞 34!, 세로 104^, 가로 98^\n온몸 {n} = 위 0, 앞 0, 세로 100, 가로 100\n"),
            new Ready("돌진", "멀리까지 달려들었다가 돌아와요", "온몸 0 = 앞 0, 기울기 0\n온몸 {h*0.5} = 앞 -18!, 기울기 -8!\n온몸 {h} = 앞 95!, 기울기 20!\n온몸 {h+4} = 앞 90!, 기울기 12!\n온몸 {n} = 앞 0, 기울기 0\n"),
            new Ready("빙글 돌려치기", "한 바퀴 돌면서 때려요", "중심 = 가운데\n온몸 0 = 기울기 0, 앞 0\n온몸 {h*0.4} = 기울기 -25!, 앞 -8!\n온몸 {h} = 기울기 330, 앞 30!\n온몸 {h+5} = 기울기 360, 앞 28!\n온몸 {n} = 기울기 360, 앞 0\n"),
            new Ready("부풀었다 터뜨리기", "커졌다가 확 줄면서 때려요", "온몸 0 = 크기 100, 앞 0\n온몸 {h*0.8} = 크기 135^, 앞 -4!\n온몸 {h} = 크기 88^, 앞 22!\n온몸 {h+5} = 크기 106^, 앞 14!\n온몸 {n} = 크기 100, 앞 0\n"),
            new Ready("내뿜기", "젖혔다가 앞으로 숙이며 쏴요", "온몸 0 = 기울기 0\n온몸 {h*0.75} = 기울기 -20!, 세로 106^\n온몸 {h} = 기울기 16!, 앞 8!, 세로 96^\n온몸 {h+3} = 기울기 12!, 앞 4!\n온몸 {h+6} = 기울기 16!, 앞 8!\n온몸 {n} = 기울기 0, 앞 0, 세로 100\n"),
            new Ready("쿵 넘어지기", "앞으로 넘어지며 깔아뭉개요", "온몸 0 = 기울기 0\n온몸 {h*0.5} = 기울기 -12!\n온몸 {h} = 기울기 82, 위 12\n온몸 {h+8} = 기울기 82, 위 12\n온몸 {n} = 기울기 0, 위 0\n") };

    private static final Ready[] BACK = {
            new Ready("뒤로 튕기기", "몸이 젖혀지며 떠올라요", "온몸 0 = 위 0, 기울기 0\n온몸 {n*0.4} = 위 34!, 기울기 -28!\n온몸 {n*0.8} = 위 0, 기울기 -10!\n온몸 {n} = 위 0, 기울기 0\n"),
            new Ready("빙글 날아가기", "뒤로 한 바퀴 돌아요", "중심 = 가운데\n온몸 0 = 위 0, 기울기 0\n온몸 {n*0.5} = 위 48!, 기울기 -180\n온몸 {n} = 위 0, 기울기 -360\n"),
            new Ready("통통 튀기", "공처럼 두 번 튀어요", "온몸 0 = 위 0\n온몸 {n*0.28} = 위 32!, 세로 108^\n온몸 {n*0.55} = 위 0, 세로 78^\n온몸 {n*0.78} = 위 13!, 세로 104^\n온몸 {n} = 위 0, 세로 100\n"),
            new Ready("납작해지기", "찌그러졌다가 돌아와요", "온몸 0 = 세로 100, 가로 100\n온몸 {n*0.2} = 세로 55^, 가로 135^\n온몸 {n*0.55} = 세로 118^, 가로 88^\n온몸 {n*0.8} = 세로 94^, 가로 104^\n온몸 {n} = 세로 100, 가로 100\n"),
            new Ready("쓰러졌다 일어나기", "뒤로 넘어졌다가 벌떡 일어나요", "온몸 0 = 기울기 0\n온몸 {n*0.3} = 기울기 -85, 위 12\n온몸 {n*0.65} = 기울기 -85, 위 12\n온몸 {n} = 기울기 0, 위 0\n"),
            new Ready("부르르 떨기", "아파서 떨어요", "이어지기 = 똑바로\n온몸 0 = 앞 0, 기울기 -10!\n온몸 {n*0.15} = 앞 -5!\n온몸 {n*0.3} = 앞 5!\n온몸 {n*0.45} = 앞 -5!\n온몸 {n*0.6} = 앞 5!\n온몸 {n*0.75} = 앞 -5!\n온몸 {n} = 앞 0, 기울기 0\n") };

    private static final Ready[] DOWN = { new Ready("파고들기", "땅속으로 쑥 들어가요", "온몸 0 = 위 0, 보임 100\n온몸 {n*0.3} = 위 12!\n온몸 {n} = 위 -115\n"),
            new Ready("스르르 사라지기", "흐려지며 사라져요", "온몸 0 = 보임 100\n온몸 {n} = 보임 0\n") };
    private static final Ready[] UNDER = { new Ready("숨기", "보이지 않아요", "온몸 0 = 보임 0\n온몸 {n} = 보임 0\n"),
            new Ready("머리만 내밀기", "머리만 보이며 움직여요", "온몸 0 = 위 -72\n온몸 {n*0.5} = 위 -66\n온몸 {n} = 위 -72\n") };
    private static final Ready[] UP = { new Ready("솟아오르기", "땅에서 튀어나와요", "온몸 0 = 위 -115\n온몸 {n*0.6} = 위 30!\n온몸 {n} = 위 0\n"),
            new Ready("스르르 나타나기", "흐릿하다가 또렷해져요", "온몸 0 = 보임 0\n온몸 {n} = 보임 100\n") };

    public static Ready[] ready(UType t) {
        return new Ready[][] { WALK, IDLE, HIT, BACK, DOWN, UNDER, UP }[Arrays.asList(TYPES).indexOf(t)];
    }

    /** 동작이 비어 있을 때 쓰는 길이. 넉백은 엔진이 밀려나는 시간과 같게 함 */
    public static int length(AnimCE a, UType t, int hit) {
        MaAnim ma = PadMotion.motion(a, t);
        int n = ma == null || ma.n == 0 || ma.max < 3 ? 0 : ma.max;
        if (t == UType.HB)
            return n < 12 ? 23 : n;
        if (t == UType.ATK)
            return Math.max(n, hit + 12);
        return n == 0 ? 30 : n;
    }

    // ---- 설명

    public static final String MANUAL = "'온몸 10 = 앞 20, 기울기 15'처럼 적어요. 10은 프레임 번호이고 30이 1초예요. 적은 프레임 사이는 저절로 이어져요.\n\n"
            + "길이: 동작 전체 프레임 수\n앞, 뒤: 앞이나 뒤로 가는 거리. 100이 캐릭터 키만큼\n위, 아래: 위나 아래로 가는 거리. 100이 캐릭터 키만큼\n기울기: 도. 0보다 크면 앞으로 숙이고, 작으면 뒤로 젖혀요. 360은 한 바퀴\n"
            + "크기, 가로, 세로: %. 100이 원래 크기\n보임: 0은 안 보임, 100은 다 보임\n중심: 발 또는 가운데. 돌 때 어디를 중심으로 도는지\n원래 동작: 유지(원래 팔다리 움직임 위에 더함) 또는 멈춤\n이어지기: 부드럽게 또는 똑바로\n"
            + "부위 3 10 = 기울기 40: 3번 부위만 움직여요. 번호는 몸 편집에서 볼 수 있어요\n\n걷기와 대기는 계속 되풀이되니 처음과 끝을 같게 하면 자연스러워요. 공격은 맞는 순간에 앞으로 가장 많이 나가면 좋아요.\n";

    public static String explain(String text, int n) {
        String[] ls = text.split("\n", -1);
        String s = n < 0 || n >= ls.length ? "" : PadCode.bare(ls[n]).replaceAll("\\s+", "");
        if (s.isEmpty())
            return "줄을 누르면 그 줄이 하는 일을 알려 줘요.";
        for (String l : MANUAL.split("\n")) {
            int e = l.indexOf(':');
            if (e > 0 && !l.startsWith("부위"))
                for (String k : l.substring(0, e).split(","))
                    if (s.startsWith(k.replace(" ", "") + "="))
                        return l;
        }
        Matcher m = Pattern.compile("(온몸|부위[0-9]+?)([0-9]{1,4})(초)?=(.*)").matcher(s);
        if (!m.matches())
            return "모르는 이름이에요. 설명서를 보고 고쳐 주세요.";
        String raw = PadCode.bare(ls[n]);
        String[] w = raw.substring(0, raw.indexOf('=')).trim().split("\\s+");
        float f;
        try {
            f = Float.parseFloat(w[w.length - 1].replace("초", "").replace("프레임", "")) / (w[w.length - 1].endsWith("초") ? 1 : 30);
        } catch (NumberFormatException e) {
            return "프레임 번호를 적어 주세요. '온몸 10 = 앞 20'";
        }
        return String.format(Locale.US, "시작하고 %.1f초가 됐을 때의 자세예요.\n", f) + (s.startsWith("온몸") ? "몸 전체가 움직여요." : "이 부위와 이어진 곳만 움직여요.")
                + "\n\n앞, 위: 100이 캐릭터 키만큼\n기울기: 0보다 크면 앞으로 숙여요\n크기, 가로, 세로: 100이 원래 크기\n보임: 0이면 안 보여요";
    }

    /** AI가 고를 수 있게 부위의 번호, 이름, 자리, 크기를 적음 (캐릭터 키의 %) */
    public static String parts(AnimCE a, float height, boolean ally) {
        a.check();
        MaModel mm = a.mamodel;
        int b = body(a);
        StringBuilder s = new StringBuilder();
        for (int i : PadCustom.visibleParts(a)) {
            double x = 0, y = 0;
            for (int k = i, c = 0; k > 0 && c < 200; k = mm.parts[k][0], c++) {
                double[] w = PadMotion.world(mm, mm.parts[k][0]);
                x += mm.parts[k][4] * w[0];
                y += mm.parts[k][5] * w[1];
            }
            if (b < 0) {
                x -= mm.confs.length > 0 ? mm.confs[0][2] * mm.parts[0][8] * 1.0 / mm.ints[0] : 0;
                y -= mm.confs.length > 0 ? mm.confs[0][3] * mm.parts[0][9] * 1.0 / mm.ints[0] : 0;
            }
            double[] w = PadMotion.world(mm, i);
            int[] c = a.imgcut.cuts[mm.parts[i][2]];
            String n = mm.strs0[i].trim();
            s.append("부위 ").append(i).append(n.isEmpty() ? "" : " (" + n + ")").append(": 앞 ").append(Math.round(x * (ally ? -1 : 1) * 100 / height)).append(", 위 ").append(Math.round(-y * 100 / height)).append(", 크기 ")
                    .append(Math.round(Math.abs(c[2] * w[0]) * 100 / height)).append("x").append(Math.round(Math.abs(c[3] * w[1]) * 100 / height));
            if (mm.parts[i][0] > 0 && mm.parts[i][0] != b)
                s.append(", 부위 ").append(mm.parts[i][0]).append("에 이어짐");
            s.append('\n');
        }
        return s.toString();
    }
}
