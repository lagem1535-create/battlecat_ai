package com.mandarin.bcu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import common.CommonStatic;
import common.battle.BasisLU;
import common.battle.SBCtrl;
import common.battle.StageBasis;
import common.battle.entity.Entity;
import common.util.stage.EStage;
import common.util.stage.Stage;
import common.util.unit.Form;

/** 화면 없이 빠르게 돌려 보는 자동 전투. 사람처럼 잘하지는 못하고, 값싼 방패를 세우고 비싼 아군을 모으는 정도로 싸움 */
public final class PadSim {
    private PadSim() {}

    public static final class Report {
        public boolean win, lose;
        /** 기기가 느려서 중간에 멈췄는지 */
        public boolean cut;
        public int seconds, enemyBase, ourBase;
        public String best = "";

        public String text() {
            String s = win ? "이겼어요" : lose ? "졌어요" : cut ? "기기가 느려서 앞부분만 봤어요" : "시간 안에 끝나지 않았어요";
            return s + ". " + (seconds >= 60 ? seconds / 60 + "분 " : "") + seconds % 60 + "초, 적 성 " + enemyBase + "% 남음, 우리 성 " + ourBase + "% 남음" + (best.isEmpty() ? "" : ", 피해를 가장 많이 준 아군: " + best);
        }
    }

    /** limit: 게임 속 몇 초까지 볼지. budget: 진짜 시간으로 몇 밀리초까지 돌릴지 */
    public static Report run(Stage st, int star, BasisLU from, int limit, long budget) {
        BasisLU lu = from.copy();
        PadPreset.use(st, lu);
        // 전투 준비 화면에서 정한 배율이 섞이지 않게 함
        float hp = EStage.padHp, atk = EStage.padAtk;
        EStage.padHp = EStage.padAtk = 1f;
        boolean delay = CommonStatic.getConfig().buttonDelay;
        Report r = new Report();
        try {
            // 단추 지연이 켜져 있으면 한 번에 한 칸만 눌려서 자동 전투가 앞 칸만 쓰게 됨. 만들 때만 끔
            CommonStatic.getConfig().buttonDelay = false;
            SBCtrl c = new SBCtrl(new CommonStatic.FakeKey() {
                public boolean pressed(int i, int j) {
                    return false;
                }

                public void remove(int i, int j) {}
            }, st, star, lu, new int[] { 1 }, 7L);
            CommonStatic.getConfig().buttonDelay = delay;
            StageBasis sb = c.sb;
            List<int[]> order = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                Form f = lu.lu.fs[i / 5][i % 5];
                if (f != null && f.du != null)
                    order.add(new int[] { i, f.du.getPrice() });
            }
            order.sort((a, b) -> b[1] - a[1]);
            long end = System.currentTimeMillis() + budget;
            int t = 0;
            for (; t < limit * 30; t++) {
                if (t % 5 == 0)
                    act(c, sb, order, lu, t);
                c.update();
                if (sb.ebase.health <= 0 || sb.ubase.health <= 0)
                    break;
                if (t % 64 == 0 && (System.currentTimeMillis() > end || Thread.currentThread().isInterrupted())) {
                    r.cut = true;
                    break;
                }
            }
            r.win = sb.ebase.health <= 0;
            r.lose = !r.win && sb.ubase.health <= 0;
            r.seconds = t / 30;
            r.enemyBase = percent(sb.ebase.health, sb.ebase.maxH);
            r.ourBase = percent(sb.ubase.health, sb.ubase.maxH);
            long most = 0;
            for (int i = 0; i < 10; i++)
                if (sb.totalDamageGiven[i / 5][i % 5] > most && lu.lu.fs[i / 5][i % 5] != null) {
                    most = sb.totalDamageGiven[i / 5][i % 5];
                    r.best = PadCode.nameOf(lu.lu.fs[i / 5][i % 5]);
                }
        } finally {
            CommonStatic.getConfig().buttonDelay = delay;
            EStage.padHp = hp;
            EStage.padAtk = atk;
        }
        return r;
    }

    private static int percent(long now, long max) {
        return max <= 0 || now <= 0 ? 0 : (int) Math.max(1, now * 100 / max);
    }

    private static void act(SBCtrl c, StageBasis sb, List<int[]> order, BasisLU lu, int t) {
        int foes = 0;
        float near = Float.MAX_VALUE;
        for (Entity e : sb.le)
            if (e.dire == 1) {
                foes++;
                near = Math.min(near, Math.abs(sb.ubase.pos - e.pos));
            }
        boolean danger = foes > 0 && near < 1500;
        if (!danger && sb.work_lv < 8)
            c.action.add(-1);
        if (sb.cannon == sb.maxCannon && foes > 0 && (near < 1200 || foes >= 4))
            c.action.add(-2);
        int shields = 0;
        for (int[] o : order) {
            boolean cheap = o[1] <= 200;
            if (cheap && shields++ >= 3 && order.size() > 5)
                continue;
            int alive = 0;
            for (Entity e : sb.le)
                if (e.dire == -1 && e.data.getPack() == lu.lu.fs[o[0] / 5][o[0] % 5])
                    alive++;
            // 적이 없을 때는 돈을 모으고, 방패는 필요한 만큼만 세움
            if (cheap ? foes > 0 && alive < (danger ? 5 : 3) : foes > 0 || t > 900 || sb.work_lv >= 4)
                c.action.add(o[0]);
        }
        // 싼 아군만 있으면 그대로 밀고 나감
        if (order.size() > 0 && order.get(0)[1] <= 200 && t > 600)
            c.action.add(order.get(0)[0]);
    }
}
