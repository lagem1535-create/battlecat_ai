package com.mandarin.bcu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import common.battle.BasisLU;
import common.battle.StageBasis;
import common.battle.data.MaskEnemy;
import common.battle.data.MaskEntity;
import common.battle.data.MaskUnit;
import common.battle.entity.Entity;
import common.pack.Identifier;
import common.pack.PackData.UserPack;
import common.pack.UserProfile;
import common.util.Data;
import common.util.stage.Limit;
import common.util.stage.SCDef;
import common.util.stage.Stage;
import common.util.unit.AbEnemy;
import common.util.unit.Enemy;
import common.util.unit.Form;
import common.util.unit.Trait;
import common.util.unit.Unit;

/** AI에게 알려 줄 진짜 게임 자료를 글로 정리함. 화면과 상관없음 */
public final class PadGuide {
    private PadGuide() {}

    public static final int LEVEL = 30;

    private static List<String> traits(MaskEntity d) {
        List<String> ans = new ArrayList<>();
        for (Trait t : d.getTraits())
            for (int i = 0; i < PadCode.TRAITS.length; i++)
                if (t.id.pack.equals(Identifier.DEF) && t.id.id == PadCode.TRAIT_IDS[i])
                    ans.add(PadCode.TRAITS[i].replace("(하얀 적)", ""));
        return ans;
    }

    private static String skills(MaskEntity d) {
        List<String> ans = new ArrayList<>();
        for (int i = 0; i < PadCode.ABIS.length; i++)
            if ((d.getAbi() & PadCode.ABI_IDS[i]) != 0)
                ans.add(PadCode.ABIS[i]);
        for (int i = 0; i < Data.PROC_TOT; i++)
            if (d.getProc().getArr(i).exists())
                ans.add(PadCode.procName(i));
        return ans.isEmpty() ? "" : ", 능력 " + String.join("/", ans);
    }

    private static long atk(MaskEntity d, double m) {
        return Math.round(d.allAtk() * m);
    }

    private static long dps(MaskEntity d, double m) {
        return Math.round(d.allAtk() * m * 30 / Math.max(1, d.getItv()));
    }

    private static String body(MaskEntity d, double hp, double atk) {
        return "체력 " + Math.round(d.getHp() * hp) + ", 공격력 " + atk(d, atk) + ", 초당 피해 " + dps(d, atk) + ", 사거리 " + d.getRange() + (d.isRange() ? " 범위공격" : " 단일공격") + (d.isLD() || d.isOmni() ? " 원거리" : "")
                + ", 속도 " + d.getSpeed() + ", 넉백 " + d.getHb();
    }

    private static String list(MaskEntity d, String head) {
        List<String> t = traits(d);
        return t.isEmpty() ? "" : ", " + head + " " + String.join("/", t);
    }

    public static String enemy(Enemy e, double hp, double atk, PadCode.Refs refs) {
        MaskEnemy d = e.de;
        return refs.ref(e) + " " + PadCode.nameOf(e) + ": " + body(d, hp, atk) + list(d, "속성") + skills(d);
    }

    public static String unit(Form f, PadCode.Refs refs) {
        MaskUnit d = f.du;
        double m = f.unit.lv == null ? 1 : f.unit.lv.getMult(LEVEL);
        return refs.ref(f) + " " + PadCode.nameOf(f) + ": " + body(d, m, m) + ", 비용 " + d.getPrice() + ", 재생산 " + d.getRespawn() / 30 + "초" + list(d, "대상") + skills(d);
    }

    public static float star(Stage st, int star) {
        int[] s = st.getCont().stars;
        return star < s.length ? s[star] / 100f : 1f;
    }

    /** 스테이지에 나오는 적과 규칙 */
    public static String stage(Stage st, int star, PadCode.Refs refs) {
        StringBuilder b = new StringBuilder("이름 " + PadCode.nameOf(st) + ", 적 성 체력 " + st.health + ", 전장 길이 " + st.len + ", 동시에 나오는 적 " + st.max + "마리");
        if (st.timeLimit > 0)
            b.append(", 제한 시간 ").append(st.timeLimit).append("분");
        b.append(limit(st, star));
        b.append('\n');
        double m = star(st, star);
        for (SCDef.Line l : st.data.datas) {
            AbEnemy a = Identifier.get(l.enemy);
            if (!(a instanceof Enemy))
                continue;
            double hp = (l.multiple == 0 ? 100 : l.multiple) * m / 100, atk = (l.multiple == 0 ? 100 : l.mult_atk) * m / 100;
            b.append("- ").append(enemy((Enemy) a, hp, atk, refs)).append(" | ").append(l.number == 0 ? "끝없이" : l.number + "마리").append(", 처음 ").append(l.spawn_0 < 0 ? "성 조건이 맞고 " : "").append(Math.abs(l.spawn_0) / 30).append("초, 다시 ").append(l.respawn_0 / 30).append("~")
                    .append(l.respawn_1 / 30).append("초");
            if (l.castle_0 < 100)
                b.append(", 적 성 체력 ").append(l.castle_0).append("% 이하일 때");
            if (l.boss > 0)
                b.append(", 보스");
            b.append('\n');
        }
        return b.toString();
    }

    /** 출격 제한을 글로 적음. 없으면 빈 글 */
    public static String limit(Stage st, int star) {
        Limit l = st.getLim(star);
        if (l == null)
            return "";
        List<String> s = new ArrayList<>();
        if (l.rare != 0) {
            String[] n = { "기본", "EX", "레어", "슈퍼레어", "울트라슈퍼레어", "레전드레어" };
            List<String> r = new ArrayList<>();
            for (int i = 0; i < n.length; i++)
                if ((l.rare >> i & 1) != 0)
                    r.add(n[i]);
            s.add("희귀도 " + String.join("/", r) + "만");
        }
        if (l.num > 0)
            s.add("동시에 " + l.num + "마리까지");
        if (l.line == 1)
            s.add("편성 첫 줄만");
        if (l.min > 0)
            s.add("비용 " + l.min + "원 이상");
        if (l.max > 0)
            s.add("비용 " + l.max + "원 이하");
        if (l.group != null)
            s.add("정해진 캐릭터만");
        return s.isEmpty() ? "" : ", 출격 제한: " + String.join(", ", s);
    }

    public static boolean allowed(Form f, Stage st, int star) {
        Limit l = st.getLim(star);
        return l == null || !l.unusable(f.du, st.getCont().price);
    }

    /** 지금 전투의 상황. 전투를 멈춘 동안 불러야 함 */
    public static String battle(StageBasis b, PadCode.Refs refs) {
        StringBuilder s = new StringBuilder();
        s.append("지난 시간 ").append(b.time / 30).append("초, 돈 ").append(b.money / 100).append("원 (최대 ").append(b.maxMoney / 100).append("원), 지갑 레벨 ").append(b.work_lv).append(", 대포 ").append(b.maxCannon == 0 ? 0 : b.cannon * 100L / b.maxCannon).append("% 참\n");
        s.append("적 성 체력 ").append(b.ebase.health).append("/").append(b.ebase.maxH).append(", 우리 성 체력 ").append(b.ubase.health).append("/").append(b.ubase.maxH).append(", 두 성 사이 거리 ").append(Math.round(Math.abs(b.ubase.pos - b.ebase.pos))).append('\n');
        for (int dire : new int[] { 1, -1 }) {
            Map<Object, float[]> all = new LinkedHashMap<>();
            for (Entity e : b.le)
                if (e.dire == dire && e != b.ebase && e.health > 0) {
                    float[] v = all.computeIfAbsent(e.data.getPack(), k -> new float[] { 0, 0, 0, Float.MAX_VALUE });
                    v[0]++;
                    v[1] += e.health;
                    v[2] += e.maxH;
                    v[3] = Math.min(v[3], Math.abs((dire == 1 ? b.ubase.pos : b.ebase.pos) - e.pos));
                }
            s.append(dire == 1 ? "나와 있는 적:" : "나와 있는 아군:").append(all.isEmpty() ? " 없음" : "").append('\n');
            for (Map.Entry<Object, float[]> e : all.entrySet()) {
                float[] v = e.getValue();
                s.append("- ").append(PadCode.nameOf(e.getKey())).append(" ").append((int) v[0]).append("마리, 남은 체력 ").append(Math.round(v[1] * 100 / Math.max(1, v[2]))).append("%, ").append(dire == 1 ? "우리 성까지 " : "적 성까지 ").append(Math.round(v[3])).append('\n');
            }
        }
        s.append("출격 칸:\n");
        for (int i = 0; i < 2; i++)
            for (int j = 0; j < 5; j++) {
                Form f = b.b.lu.fs[i][j];
                if (f == null || b.elu.price[i][j] < 0)
                    continue;
                s.append("- ").append(PadCode.nameOf(f)).append(" ").append(b.elu.price[i][j] / 100).append("원, ").append(b.elu.cool[i][j] > 0 ? b.elu.cool[i][j] / 30 + 1 + "초 뒤에 낼 수 있음" : b.elu.price[i][j] > b.money ? "돈이 모자람" : "바로 낼 수 있음").append('\n');
            }
        return s.toString();
    }

    public static String lineup(BasisLU lu, PadCode.Refs refs) {
        StringBuilder b = new StringBuilder();
        for (Form[] r : lu.lu.fs)
            for (Form f : r)
                if (f != null)
                    b.append("- ").append(unit(f, refs)).append('\n');
        return b.length() == 0 ? "비어 있음\n" : b.toString();
    }

    /** 이 스테이지에 쓸 만한 아군을 진짜 능력치로 골라 줌 */
    public static List<Form> candidates(Stage st, int star) {
        Map<Integer, Double> foes = new LinkedHashMap<>();
        double far = 0;
        for (SCDef.Line l : st.data.datas) {
            AbEnemy a = Identifier.get(l.enemy);
            if (!(a instanceof Enemy))
                continue;
            MaskEnemy d = ((Enemy) a).de;
            double w = Math.log10(10 + (double) d.getHp() * Math.max(1, l.multiple) / 100) + (l.boss > 0 ? 3 : 0);
            for (Trait t : d.getTraits())
                if (t.id.pack.equals(Identifier.DEF))
                    foes.merge(t.id.id, w, Math::max);
            far = Math.max(far, d.getRange());
        }
        List<Form> all = new ArrayList<>();
        for (Unit u : UserProfile.getBCData().units.getList())
            if (u.forms.length > 0 && u.forms[u.forms.length - 1].du.getPrice() > 0 && allowed(u.forms[u.forms.length - 1], st, star))
                all.add(u.forms[u.forms.length - 1]);
        Set<Form> ans = new LinkedHashSet<>();
        final double reach = far;
        top(ans, all, 10, f -> f.du.getPrice() > 200 || f.du.getRespawn() > 300 ? -1 : hp(f) / f.du.getPrice());
        top(ans, all, 24, f -> {
            double s = 0;
            for (Trait t : f.du.getTraits())
                if (t.id.pack.equals(Identifier.DEF))
                    s = Math.max(s, foes.getOrDefault(t.id.id, 0.0));
            return s == 0 || skills(f.du).isEmpty() ? -1 : s * Math.log10(10 + dpsOf(f)) * Math.log10(10 + hp(f));
        });
        top(ans, all, 12, f -> f.du.getRange() <= reach ? -1 : dpsOf(f) * Math.log10(10 + hp(f)) / Math.sqrt(f.du.getPrice()));
        if (foes.containsKey(3))
            top(ans, all, 6, f -> f.du.getProc().CRIT.exists() ? f.du.getProc().CRIT.prob * 1.0 / Math.max(1, f.du.getItv()) : -1);
        return new ArrayList<>(ans);
    }

    private static double mult(Form f) {
        return f.unit.lv == null ? 1 : f.unit.lv.getMult(LEVEL);
    }

    private static double hp(Form f) {
        return f.du.getHp() * mult(f);
    }

    private static double dpsOf(Form f) {
        return dps(f.du, mult(f));
    }

    private static void top(Set<Form> to, List<Form> all, int n, java.util.function.ToDoubleFunction<Form> score) {
        List<Object[]> ls = new ArrayList<>();
        for (Form f : all) {
            double s = score.applyAsDouble(f);
            if (s > 0 && !to.contains(f))
                ls.add(new Object[] { f, s });
        }
        ls.sort(Comparator.comparingDouble(x -> -(double) x[1]));
        for (int i = 0; i < Math.min(n, ls.size()); i++)
            to.add((Form) ls.get(i)[0]);
    }

    /** 새 캐릭터의 바탕으로 고를 수 있는 캐릭터. 부탁한 말에 이름이 나온 것을 먼저 넣음 */
    public static String bases(String ask, UserPack pack, int count) {
        PadCode.Refs refs = new PadCode.Refs(pack);
        Set<Object> ls = new LinkedHashSet<>();
        List<Object> all = new ArrayList<>();
        for (Enemy e : pack.enemies.getList())
            all.add(e);
        for (Enemy e : UserProfile.getBCData().enemies.getList())
            all.add(e);
        for (Unit u : UserProfile.getBCData().units.getList())
            for (Form f : u.forms)
                all.add(f);
        String q = ask.replaceAll("[^가-힣A-Za-z0-9 ]", " ").toLowerCase(Locale.ROOT);
        for (Object o : all) {
            if (ls.size() >= 40)
                break;
            String n = PadCode.nameOf(o).toLowerCase(Locale.ROOT);
            if (n.length() >= 2 && q.contains(n))
                ls.add(o);
            else
                for (String w : q.split(" +"))
                    if (w.length() >= 2 && n.contains(w))
                        ls.add(o);
        }
        for (Enemy e : UserProfile.getBCData().enemies.getList()) {
            if (e.id.id >= count)
                break;
            ls.add(e);
        }
        for (Unit u : UserProfile.getBCData().units.getList()) {
            if (u.id.id >= count / 2)
                break;
            ls.add(u.forms[0]);
        }
        StringBuilder b = new StringBuilder();
        for (Object o : ls) {
            MaskEntity d = o instanceof Enemy ? ((Enemy) o).de : ((Form) o).du;
            b.append(refs.ref(o)).append(' ').append(PadCode.nameOf(o)).append(" (체력 ").append(d.getHp()).append(", 공격 ").append(d.allAtk()).append(", 사거리 ").append(d.getRange()).append(")\n");
        }
        return b.toString();
    }
}
