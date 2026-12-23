package com.mandarin.bcu;

import common.battle.BasisLU;
import common.battle.StageBasis;
import common.battle.Treasure;
import common.battle.data.AtkDataModel;
import common.battle.data.CustomEnemy;
import common.battle.data.CustomUnit;
import common.battle.data.MaskEnemy;
import common.battle.entity.EUnit;
import common.battle.entity.Entity;
import common.pack.Identifier;
import common.pack.PackData.UserPack;
import common.pack.Source.Workspace;
import common.pack.UserProfile;
import common.util.Data;
import common.util.stage.SCDef;
import common.util.stage.Stage;
import common.util.unit.EForm;
import common.util.unit.Enemy;
import common.util.unit.Form;
import common.util.unit.Trait;
import common.util.unit.Unit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 대결: 아군끼리, 적끼리, 아군과 적. 원래 능력 그대로 저절로 싸움 */
public final class PadDuel {
    private PadDuel() {}

    /** 한 편의 한 칸. who는 Form이나 Enemy. power는 아군이면 레벨, 적이면 배율(%) */
    public static final class Fighter {
        public final Object who;
        public int count, power;

        public Fighter(Object who, int count, int power) {
            this.who = who;
            this.count = count;
            this.power = power;
        }
    }

    public static final String NAME = "대결장";
    private static final String ID = "padduel0";

    /** 이번 대결에서 오른쪽에 설 아군들 */
    private static final List<Object[]> right = new ArrayList<>();
    private static Stage stage;
    /** 게임 규칙에 맞게 두 편의 자리를 바꿨는지 */
    public static boolean swapped;

    public static boolean isDuel(Stage s) {
        return s != null && s == stage;
    }

    /** 대결 때만 쓰는 팩을 지움. 앱이 중간에 꺼졌으면 남아 있을 수 있음 */
    public static void clear() {
        UserPack p = UserProfile.getUserPack(ID);
        if (p != null)
            p.delete();
        stage = null;
        right.clear();
    }

    public static boolean isDuelPack(UserPack p) {
        return ID.equals(p.getSID());
    }

    /** 속성이 맞을 때만 걸리는 능력. 아군끼리는 속성이 없어서 걸리지 않음 */
    private static final int[] BY_TRAIT = { Data.P_KB, Data.P_STOP, Data.P_SLOW, Data.P_WEAK, Data.P_WARP, Data.P_CURSE, Data.P_SEAL, Data.P_POISON, Data.P_ARMOR, Data.P_IMUATK };

    private static int cut(double v) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(v)));
    }

    /** 두 편을 붙이는 스테이지를 만듦. lu의 보물이 아군에게 적용됨 */
    public static Stage build(List<Fighter> l, List<Fighter> r, BasisLU lu) throws Exception {
        clear();
        swapped = l.get(0).who instanceof Form && r.get(0).who instanceof Enemy;
        // 왼쪽이 아군, 오른쪽이 적이면 자리만 바꾸면 게임과 똑같이 싸울 수 있음
        if (swapped) {
            List<Fighter> t = l;
            l = r;
            r = t;
        }
        UserPack p = UserProfile.initJsonPack(ID);
        p.desc.names.put(NAME);
        p.desc.author = "";
        Treasure t = lu.t();
        Stage st = PadCustom.newStage(p, null, 0, NAME);
        st.len = 3400;
        st.health = 2000000000;
        st.max = 50;
        st.non_con = true;
        st.data.datas = new SCDef.Line[0];
        for (Fighter f : l) {
            Enemy e;
            double hp, atk;
            if (f.who instanceof Enemy) {
                e = (Enemy) f.who;
                hp = atk = f.power;
            } else {
                Form a = (Form) f.who;
                e = PadCustom.newEnemy(p, a.du, a.anim, PadCode.nameOf(a), true);
                CustomEnemy d = (CustomEnemy) e.de;
                d.traits.clear();
                List<AtkDataModel> all = new ArrayList<>(Arrays.asList(d.atks));
                all.add(d.rep);
                for (AtkDataModel m : all)
                    for (int i : BY_TRAIT)
                        PadCustom.disable(d, m.proc.getArr(i));
                double k = a.unit.lv.getMult(f.power) * 100;
                hp = k * t.getDefMulti();
                atk = k * t.getAtkMulti();
            }
            SCDef.Line x = PadCustom.addLine(st, e);
            x.multiple = Math.max(1, cut(hp));
            x.mult_atk = Math.max(1, cut(atk));
            x.number = f.count;
            x.spawn_0 = 1;
            x.respawn_0 = x.respawn_1 = 1;
            x.castle_0 = 100;
        }
        for (Fighter f : r) {
            Form a;
            int level;
            if (f.who instanceof Form) {
                a = (Form) f.who;
                level = f.power;
            } else {
                Enemy e = (Enemy) f.who;
                Unit u = PadCustom.newUnit(p, Collections.singletonList(e.de), Collections.singletonList(e.anim), Collections.singletonList(PadCode.nameOf(e)), null, true, null);
                a = u.forms[0];
                level = 1;
                CustomUnit d = (CustomUnit) a.du;
                double k = f.power / 100.0 * ((MaskEnemy) e.de).multi(lu) / u.lv.getMult(1);
                d.hp = Math.max(1, cut(d.hp * k / t.getDefMulti()));
                List<AtkDataModel> all = new ArrayList<>(Arrays.asList(d.atks));
                all.add(d.rep);
                Trait metal = UserProfile.getBCData().traits.get(Data.TRAIT_METAL);
                if (e.de.getTraits().contains(metal))
                    d.abi |= Data.AB_METALIC;
                for (AtkDataModel m : all) {
                    m.atk = cut(m.atk * k / t.getAtkMulti());
                    // 적의 능력은 속성을 가리지 않으므로 아군 자리에서도 늘 통하게 함
                    m.specialTrait = true;
                }
            }
            right.add(new Object[] { a, level, f.count });
        }
        stage = st;
        return st;
    }

    /** 전투가 시작될 때 오른쪽 편을 한꺼번에 내보냄 */
    public static void join(StageBasis sb) {
        if (!isDuel(sb.st))
            return;
        for (Object[] x : right) {
            Form f = (Form) x[0];
            f.anim.check();
            for (int i = 0; i < (int) x[2]; i++) {
                EUnit u = new EForm(f, (int) x[1]).invokeEntity(sb, (int) x[1], f.du.getFront(), f.du.getBack());
                u.added(-1, sb.st.len - 700);
                sb.le.add(u);
            }
        }
        sb.le.sort(java.util.Comparator.comparingInt(e -> e.currentLayer));
    }

    /** 이번 대결은 편성을 쓰지 않음 */
    public static void empty(Stage s, BasisLU lu) {
        if (!isDuel(s))
            return;
        for (Form[] r : lu.lu.fs)
            Arrays.fill(r, null);
        lu.lu.renew();
    }

    public static int alive(StageBasis sb, int dire) {
        int n = 0;
        for (Entity e : sb.le)
            if (e.dire == dire && e.anim.dead < 0 && e != sb.ebase)
                n++;
        return n;
    }

    /** 0은 아직, 1은 왼쪽, -1은 오른쪽, 2는 무승부 */
    public static int winner(StageBasis sb) {
        if (sb.time < 90)
            return 0;
        int l = alive(sb, 1), r = alive(sb, -1);
        if (l == 0 && r == 0)
            return 2;
        if (l == 0 || r == 0)
            return l > 0 ? 1 : -1;
        return sb.time > 9000 ? 2 : 0;
    }

    /** 남은 체력. 한 편의 처음 체력을 다 합친 것과 비교하지 않고 살아 있는 것만 셈 */
    public static String left(StageBasis sb, int dire) {
        StringBuilder b = new StringBuilder();
        for (Entity e : sb.le)
            if (e.dire == dire && e.anim.dead < 0 && e != sb.ebase)
                b.append(b.length() > 0 ? "\n" : "").append(PadCode.nameOf(e.data.getPack())).append("  체력 ").append(e.health).append(" / ").append(e.maxH);
        return b.toString();
    }
}
