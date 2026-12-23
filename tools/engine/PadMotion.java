package common.util.anim;

import common.util.anim.AnimU.UType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 엔진의 동작 데이터(maanim)를 프레임 단위로 읽고 고침. 다른 캐릭터의 부위를 동작과 함께 옮겨 붙임 */
public final class PadMotion {
    private PadMotion() {}

    public static final int X = 4, Y = 5, SCALE = 8, ANGLE = 11, OPACITY = 12;

    /** 아무 동작도 없을 때의 값 */
    public static int neutral(MaModel mm, int m) {
        return m == 8 || m == 9 || m == 10 || m == 53 ? mm.ints[0] : m == 12 ? mm.ints[2] : 0;
    }

    private static List<Part> tracks(MaAnim ma, int part, int m) {
        List<Part> ans = new ArrayList<>();
        for (Part p : ma.parts)
            if (p.ints[0] == part && p.ints[1] == m)
                ans.add(p);
        return ans;
    }

    /** 엔진과 똑같은 방법으로 f 프레임의 값을 구함. 값이 정해지지 않은 프레임은 now 그대로 */
    private static float at(MaAnim ma, Part p, int f, EPart[] ent, float now) {
        int loop = p.ints[2], lmax = p.max - p.fir;
        int mf = loop == -1 ? p.max : ma.max + 1;
        float frame = mf == 0 ? 0 : (f + p.off) % mf;
        p.vd = now;
        if (loop > 0 && lmax != 0) {
            if (frame > p.fir + loop * lmax) {
                p.ensureLast(ent);
                return p.vd;
            }
            if (frame > p.fir)
                frame = frame < p.fir + loop * lmax ? p.fir + (frame - p.fir) % lmax : p.max;
        }
        p.update(frame, ent);
        return p.vd;
    }

    /** 부위의 한 값(m)을 모든 프레임에서 읽음 */
    public static int[] sample(AnimD<?, ?> a, MaAnim ma, int part, int m) {
        int[] ans = new int[ma.max + 1];
        int zero = m == 2 ? a.mamodel.parts[part][2] : neutral(a.mamodel, m);
        List<Part> ps = tracks(ma, part, m);
        if (ps.isEmpty()) {
            Arrays.fill(ans, zero);
            return ans;
        }
        EPart[] ent = new EPart[a.mamodel.n];
        MaModel copy = a.mamodel.clone();
        for (int i = 0; i < ent.length; i++)
            ent[i] = new EPart(copy, a, copy.parts[i], "", i, ent);
        float v = zero;
        for (int f = 0; f < ans.length; f++) {
            for (Part p : ps)
                v = at(ma, p, f, ent, v);
            ans[f] = Math.round(v);
        }
        return ans;
    }

    /** 프레임마다의 값을 꼭 필요한 키만 남긴 한 줄로 만듦 */
    private static Part pack(int part, int m, int loop, int[] vs) {
        List<int[]> ks = new ArrayList<>();
        ks.add(new int[] { 0, vs[0], 0, 0 });
        int i = 0;
        while (i < vs.length - 1) {
            int best = i + 1;
            for (int j = i + 2; j < vs.length; j++) {
                boolean ok = m != 2;
                for (int k = i + 1; k < j && ok; k++)
                    ok = vs[i] + (int) ((vs[j] - vs[i]) * ((k - i) * 1f / (j - i))) == vs[k];
                if (m == 2)
                    ok = vs[j - 1] == vs[i];
                if (!ok)
                    break;
                best = j;
            }
            if (m == 2)
                ks.get(ks.size() - 1)[2] = 1;
            ks.add(new int[] { best, vs[best], m == 2 ? 1 : 0, 0 });
            i = best;
        }
        Part p = new Part(part, m);
        p.ints[2] = loop;
        p.moves = ks.toArray(new int[0][]);
        p.n = p.moves.length;
        p.validate();
        return p;
    }

    private static void set(MaAnim ma, List<Part> ps) {
        ma.parts = ps.toArray(new Part[0]);
        ma.n = ma.parts.length;
        ma.validate();
    }

    /** 고치기 쉬운 한 줄(0 프레임부터 끝까지)로 바꿔 돌려줌. 보이는 움직임은 같음 */
    private static Part plain(AnimD<?, ?> a, MaAnim ma, int part, int m) {
        List<Part> old = tracks(ma, part, m);
        if (old.size() == 1) {
            Part p = old.get(0);
            if (p.off == 0 && p.n > 1 && p.ints[2] == 1 && p.moves[0][0] == 0 && p.max == ma.max)
                return p;
        }
        int[] vs = ma.max < 2 ? new int[20] : sample(a, ma, part, m);
        if (ma.max < 2)
            Arrays.fill(vs, neutral(a.mamodel, m));
        Part p = pack(part, m, 1, vs);
        List<Part> ls = new ArrayList<>(Arrays.asList(ma.parts));
        int at = old.isEmpty() ? ls.size() : ls.indexOf(old.get(old.size() - 1));
        ls.add(at, p);
        ls.removeAll(old);
        set(ma, ls);
        return p;
    }

    /** f 프레임의 값을 v로 정함. 앞뒤 키 사이는 자연스럽게 이어짐 */
    public static void setKey(AnimD<?, ?> a, MaAnim ma, int part, int m, int f, int v) {
        Part p = plain(a, ma, part, m);
        List<int[]> ks = new ArrayList<>(Arrays.asList(p.moves));
        int i = 0;
        while (i < ks.size() && ks.get(i)[0] < f)
            i++;
        if (i < ks.size() && ks.get(i)[0] == f)
            ks.get(i)[1] = v;
        else
            ks.add(i, new int[] { f, v, 0, 0 });
        p.moves = ks.toArray(new int[0][]);
        p.n = p.moves.length;
        p.validate();
        ma.validate();
    }

    /** 부위에 키가 있는 프레임들 */
    public static java.util.TreeSet<Integer> keys(MaAnim ma, int part) {
        java.util.TreeSet<Integer> ans = new java.util.TreeSet<>();
        for (Part p : ma.parts)
            if (p.ints[0] == part)
                for (int[] k : p.moves) {
                    int f = k[0] - p.off;
                    if (f >= 0 && f <= ma.max)
                        ans.add(f);
                }
        return ans;
    }

    /** f 프레임의 키를 지움. 처음과 끝 키는 남김 */
    public static boolean removeKey(MaAnim ma, int part, int f) {
        boolean hit = false;
        for (Part p : ma.parts)
            if (p.ints[0] == part && p.n > 2) {
                List<int[]> ks = new ArrayList<>(Arrays.asList(p.moves));
                for (int i = ks.size() - 2; i > 0; i--)
                    if (ks.get(i)[0] - p.off == f) {
                        ks.remove(i);
                        hit = true;
                    }
                p.moves = ks.toArray(new int[0][]);
                p.n = p.moves.length;
                p.validate();
            }
        ma.validate();
        return hit;
    }

    /** 부위의 움직임을 모두 지움. 그림을 바꾸는 줄은 남김. 길이가 줄지 않게 함 */
    public static void clear(AnimD<?, ?> a, MaAnim ma, int part) {
        int len = ma.max;
        List<Part> ls = new ArrayList<>();
        for (Part p : ma.parts)
            if (p.ints[0] != part || p.ints[1] == 2)
                ls.add(p);
        set(ma, ls);
        if (ma.max < len)
            hold(a, ma, part, len);
    }

    /** 아무 일도 하지 않으면서 길이만 지키는 줄 */
    private static void hold(AnimD<?, ?> a, MaAnim ma, int part, int len) {
        int[] vs = new int[len + 1];
        List<Part> ls = new ArrayList<>(Arrays.asList(ma.parts));
        ls.add(pack(part, X, 1, vs));
        set(ma, ls);
    }

    private static void stretch(Part p, float k) {
        int off = p.off;
        List<int[]> ks = new ArrayList<>();
        for (int[] o : p.moves) {
            int[] n = o.clone();
            n[0] = Math.round((o[0] - off) * k);
            if (!ks.isEmpty() && ks.get(ks.size() - 1)[0] == n[0])
                ks.remove(ks.size() - 1);
            ks.add(n);
        }
        p.moves = ks.toArray(new int[0][]);
        p.n = p.moves.length;
        p.off = 0;
        p.validate();
    }

    /** 동작 전체 길이를 바꿈 (모든 부위가 함께 빨라지거나 느려짐) */
    public static void setLength(MaAnim ma, int len) {
        if (ma.max < 1 || ma.n == 0)
            return;
        float k = len * 1f / ma.max;
        for (Part p : ma.parts)
            stretch(p, k);
        ma.validate();
    }

    /** 부위의 한 값을 프레임마다 정한 값으로 바꿈. vs가 null이면 그 줄을 지움 */
    public static void setTrack(AnimD<?, ?> a, MaAnim ma, int part, int m, int[] vs) {
        int len = ma.max;
        List<Part> ls = new ArrayList<>(Arrays.asList(ma.parts));
        ls.removeAll(tracks(ma, part, m));
        if (vs != null)
            ls.add(pack(part, m, 1, vs));
        set(ma, ls);
        if (vs == null && ma.max < len)
            hold(a, ma, part, len);
    }

    /** 길이가 len인 동작으로 맞춤. 비어 있던 동작이면 가만히 있는 동작을 만듦 */
    public static void fitLength(AnimD<?, ?> a, MaAnim ma, int part, int len) {
        if (ma.n == 0 || ma.max < 2)
            hold(a, ma, part, len);
        else if (ma.max != len)
            setLength(ma, len);
    }

    /** 그림을 바꾸는 줄만 남기고 모든 부위의 움직임을 지움 */
    public static void still(AnimD<?, ?> a, MaAnim ma, int part) {
        int len = ma.max;
        List<Part> ls = new ArrayList<>();
        for (Part p : ma.parts)
            if (p.ints[1] == 2)
                ls.add(p);
        set(ma, ls);
        if (ma.max < len)
            hold(a, ma, part, len);
    }

    /** 부위의 부모를 root로 바꾸는 동작을 to로 바꾸게 고침 */
    public static void rootTo(AnimD<?, ?> a, int to) {
        for (MaAnim ma : a.anims)
            for (Part p : ma.parts)
                if (p.ints[1] == 0 && p.ints[0] != to)
                    for (int[] k : p.moves)
                        if (k[1] == 0)
                            k[1] = to;
    }

    public static MaAnim motion(AnimD<?, ?> a, UType t) {
        for (int i = 0; i < a.types.length && i < a.anims.length; i++)
            if (a.types[i] == t)
                return a.anims[i];
        return null;
    }

    /** n 부위를 src 부위가 cut 그림을 쓰는 프레임에서만 보이게 함. 다른 프레임의 원래 그림은 그대로 나옴 */
    public static void onlyWith(AnimD<?, ?> a, int n, int src, int cut) {
        for (MaAnim ma : a.anims) {
            if (tracks(ma, src, 2).isEmpty())
                continue;
            int[] vs = sample(a, ma, src, 2);
            int full = a.mamodel.ints[2];
            for (int i = 0; i < vs.length; i++)
                vs[i] = vs[i] == cut ? full : 0;
            Part p = pack(n, OPACITY, 1, vs);
            for (int[] k : p.moves)
                k[2] = 0;
            // 서서히 사라지지 않고 딱 바뀌게 함
            List<int[]> ks = new ArrayList<>();
            for (int i = 0; i < vs.length; i++)
                if (i == 0 || i == vs.length - 1 || vs[i] != vs[i - 1])
                    ks.add(new int[] { i, vs[i], 1, 0 });
            p.moves = ks.toArray(new int[0][]);
            p.n = p.moves.length;
            p.validate();
            List<Part> ls = new ArrayList<>(Arrays.asList(ma.parts));
            ls.add(p);
            set(ma, ls);
        }
    }

    // ---- 다른 캐릭터의 부위 가져오기

    /** root와 거기 이어진 부위들. deep이 아니면 root만 */
    public static boolean[] family(MaModel mm, int root, boolean deep) {
        boolean[] ans = new boolean[mm.n];
        ans[root] = true;
        for (boolean more = deep; more;) {
            more = false;
            for (int i = 0; i < mm.n; i++)
                if (!ans[i] && mm.parts[i][0] >= 0 && mm.parts[i][0] < mm.n && ans[mm.parts[i][0]])
                    ans[i] = more = true;
        }
        return ans;
    }

    /** 가져올 부위들이 쓰는 그림 번호. 움직이며 바뀌는 그림도 모두 포함 */
    public static int[] cuts(AnimD<?, ?> a, boolean[] in, boolean motion) {
        java.util.TreeSet<Integer> ans = new java.util.TreeSet<>();
        for (int i = 0; i < in.length; i++)
            if (in[i])
                ans.add(Math.max(0, a.mamodel.parts[i][2]));
        if (motion)
            for (MaAnim ma : a.anims)
                for (Part p : ma.parts)
                    if (p.ints[1] == 2 && p.ints[0] < in.length && in[p.ints[0]] && p.n > 0) {
                        int lo = Integer.MAX_VALUE, hi = 0;
                        for (int[] k : p.moves) {
                            lo = Math.min(lo, k[1]);
                            hi = Math.max(hi, k[1]);
                        }
                        for (int k = Math.max(0, lo); k <= hi && k < a.imgcut.n; k++)
                            ans.add(k);
                    }
        int[] r = new int[ans.size()];
        int n = 0;
        for (int k : ans)
            r[n++] = k;
        return r;
    }

    /** 부모까지 곱한 크기 {가로, 세로}. 음수는 뒤집힘 */
    public static double[] world(MaModel mm, int i) {
        double x = 1, y = 1;
        for (int k = 0; i >= 0 && i < mm.n && k < 200; k++) {
            x *= mm.parts[i][8] * 1.0 / mm.ints[0];
            y *= mm.parts[i][9] * 1.0 / mm.ints[0];
            i = mm.parts[i][0];
        }
        return new double[] { x, y };
    }

    /**
     * src의 부위들을 dst의 parent에 붙임. 그림은 이미 dst 시트의 first번 그림부터 cuts 순서로 들어 있어야 함.
     * 원래 게임에서 보이던 크기를 지킴. 새로 생긴 맨 위 부위 번호를 돌려줌
     */
    public static int graft(AnimCE dst, AnimD<?, ?> src, int root, boolean[] in, int[] cuts, int first, int parent, boolean motion, String name) {
        MaModel d = dst.mamodel, s = src.mamodel;
        int[] map = new int[s.n];
        Arrays.fill(map, -1);
        int n = d.n;
        for (int i = 0; i < s.n; i++)
            if (in[i])
                map[i] = n++;
        java.util.HashMap<Integer, Integer> cm = new java.util.HashMap<>();
        for (int i = 0; i < cuts.length; i++)
            cm.put(cuts[i], first + i);
        double fs = d.ints[0] * 1.0 / s.ints[0], fa = d.ints[1] * 1.0 / s.ints[1], fo = d.ints[2] * 1.0 / s.ints[2];
        double[] ws = root == 0 ? new double[] { 1, 1 } : world(s, s.parts[root][0]), wd = world(d, parent);
        double kx = wd[0] == 0 ? 1 : ws[0] / wd[0], ky = wd[1] == 0 ? 1 : ws[1] / wd[1];
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int i = 0; i < s.n; i++)
            if (in[i])
                lo = Math.min(lo, s.parts[i][3]);
        for (int i = 1; i < d.n; i++)
            hi = Math.max(hi, d.parts[i][3]);
        int shown = Math.max(0, d.parts[parent][1]);
        d.parts = Arrays.copyOf(d.parts, n);
        d.strs0 = Arrays.copyOf(d.strs0, n);
        for (int i = 0; i < s.n; i++) {
            if (!in[i])
                continue;
            int[] q = Arrays.copyOf(s.parts[i], 14);
            q[0] = i == root ? parent : map[q[0]];
            q[1] = i == 0 ? -1 : q[1] < 0 ? -1 : shown;
            Integer c = cm.get(Math.max(0, q[2]));
            q[2] = c == null ? first : c;
            q[3] = q[3] - lo + hi + 1;
            q[8] = (int) Math.round(q[8] * fs);
            q[9] = (int) Math.round(q[9] * fs);
            q[10] = (int) Math.round(q[10] * fa);
            q[11] = (int) Math.round(q[11] * fo);
            if (i == root) {
                q[8] = big(q[8] * kx);
                q[9] = big(q[9] * ky);
                q[4] = q[5] = 0;
            }
            d.parts[map[i]] = q;
            d.strs0[map[i]] = i == root ? name : "";
        }
        d.n = n;
        if (motion)
            for (int t = 0; t < dst.types.length && t < dst.anims.length; t++) {
                MaAnim from = motion(src, dst.types[t]), to = dst.anims[t];
                if (from == null)
                    continue;
                float k = to.n == 0 || to.max < 2 || from.max < 2 ? 1 : to.max * 1f / from.max;
                List<Part> ls = new ArrayList<>(Arrays.asList(to.parts));
                for (Part o : from.parts) {
                    int id = o.ints[0], m = o.ints[1];
                    if (id >= in.length || !in[id] || m == 1 || m == 3 || id == 0 && root == 0 && (m == 6 || m == 7))
                        continue;
                    Part p = o.clone();
                    p.ints[0] = map[id];
                    boolean ok = true;
                    for (int[] v : p.moves) {
                        if (m == 0) {
                            ok &= v[1] >= 0 && v[1] < s.n && map[v[1]] >= 0 && id != root;
                            if (ok)
                                v[1] = map[v[1]];
                        } else if (m == 2) {
                            Integer c = cm.get(v[1]);
                            v[1] = c == null ? first : c;
                        } else if (m == 8 || m == 9 || m == 10 || m == 53)
                            v[1] = (int) Math.round(v[1] * fs);
                        else if (m == 11)
                            v[1] = (int) Math.round(v[1] * fa);
                        else if (m == 12)
                            v[1] = (int) Math.round(v[1] * fo);
                        else if (id == root && m == 4)
                            v[1] = (int) Math.round(v[1] * kx);
                        else if (id == root && m == 5)
                            v[1] = (int) Math.round(v[1] * ky);
                    }
                    if (!ok)
                        continue;
                    if (k != 1)
                        stretch(p, k);
                    ls.add(p);
                }
                set(to, ls);
            }
        if (motion && root != 0)
            keepSeen(dst, n - count(in));
        return map[root];
    }

    private static int big(double v) {
        long r = Math.round(v);
        return r == 0 ? (v < 0 ? -1 : 1) : (int) r;
    }

    /** i가 k의 아래에 있는지 (붙이면 고리가 생기는지) */
    public static boolean under(MaModel mm, int i, int k) {
        for (int c = 0; i >= 0 && c < 200; c++, i = mm.parts[i][0])
            if (i == k)
                return true;
        return false;
    }

    /** 보이는 크기를 지키면서 붙은 곳을 바꿈 */
    public static void reparent(MaModel mm, int i, int parent) {
        double[] a = world(mm, mm.parts[i][0]), b = world(mm, parent);
        mm.parts[i][0] = parent;
        mm.parts[i][8] = big(mm.parts[i][8] * a[0] / b[0]);
        mm.parts[i][9] = big(mm.parts[i][9] * a[1] / b[1]);
    }

    private static int count(boolean[] in) {
        int c = 0;
        for (boolean b : in)
            if (b)
                c++;
        return c;
    }

    /** from번 뒤의 부위들 가운데 하나라도 보이는 프레임의 비율. 게임은 부위를 숨길 때 아주 작은 빈 그림으로 바꿈 */
    private static float seen(AnimD<?, ?> a, MaAnim ma, int from) {
        boolean[] on = new boolean[ma.max + 1];
        for (int i = from; i < a.mamodel.n; i++) {
            int[] q = a.mamodel.parts[i];
            if (q[1] < 0)
                continue;
            int[] op = sample(a, ma, i, OPACITY), cut = sample(a, ma, i, 2);
            for (int f = 0; f < on.length; f++) {
                int[] c = a.imgcut.cuts[Math.max(0, Math.min(a.imgcut.n - 1, cut[f]))];
                on[f] |= q[11] * 1.0 * op[f] / a.mamodel.ints[2] > a.mamodel.ints[2] * 0.1 && c[2] * c[3] > 40;
            }
        }
        int n = 0;
        for (boolean b : on)
            if (b)
                n++;
        return n * 1f / on.length;
    }

    /** 원래 캐릭터가 어떤 동작에서 숨기고 다른 부위로 대신 그리던 부위는, 그 동작에서도 잘 보이던 동작처럼 움직이게 함 */
    private static void keepSeen(AnimCE a, int from) {
        MaAnim ref = null;
        float best = 0;
        float[] vs = new float[a.anims.length];
        for (int i = 0; i < vs.length; i++) {
            vs[i] = seen(a, a.anims[i], from);
            if (a.anims[i].n > 0 && vs[i] > best + 0.05f) {
                best = vs[i];
                ref = a.anims[i];
            }
        }
        if (ref == null)
            return;
        for (int i = 0; i < vs.length; i++) {
            MaAnim ma = a.anims[i];
            if (ma == ref || vs[i] > best - 0.05f)
                continue;
            int len = ma.max;
            List<Part> ls = new ArrayList<>();
            for (Part p : ma.parts)
                if (p.ints[0] < from)
                    ls.add(p);
            for (Part p : ref.parts)
                if (p.ints[0] >= from) {
                    Part c = p.clone();
                    if (len > 1 && ref.max > 1)
                        stretch(c, len * 1f / ref.max);
                    ls.add(c);
                }
            set(ma, ls);
        }
    }
}
