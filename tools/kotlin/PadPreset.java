package com.mandarin.bcu;

import common.battle.BasisLU;
import common.battle.BasisSet;
import common.battle.Treasure;
import common.pack.UserProfile;
import common.util.stage.BattlePreset;
import common.util.stage.Stage;
import common.util.unit.Form;
import common.util.unit.Level;

/** 스테이지에 정해진 편성 */
public final class PadPreset {
    private PadPreset() {}

    /** 지금 편성과 보물을 스테이지에 붙임 */
    public static void set(Stage s) {
        s.preset = BattlePreset.generatePreset(BasisSet.current(), true, true, true, true, true);
        s.preset.nyc = BasisSet.current().sele.nyc.clone();
    }

    /** 내가 만든 스테이지에 정해진 편성이 있으면 이번 전투에만 씀. 저장된 편성은 바꾸지 않음 */
    public static boolean use(Stage s, BasisLU lu) {
        BattlePreset b = s.preset;
        if (b == null || UserProfile.getUserPack(s.id.pack.split("/")[0]) == null)
            return false;
        Treasure t = lu.t();
        t.tech = b.tech.clone();
        t.trea = b.trea.clone();
        t.bslv = b.bslv.clone();
        t.fruit = b.fruit.clone();
        t.gods = b.gods.clone();
        t.alien = b.alien;
        t.star = b.star;
        for (int i = 0; i < 2; i++)
            for (int j = 0; j < 5; j++) {
                Form f = b.fs[i][j];
                lu.lu.fs[i][j] = f;
                Level v = b.levels[i][j];
                if (f != null && v != null)
                    lu.lu.setLv(f.unit, v.clone());
            }
        for (int i = 0; i < 3; i++)
            if (b.nyc[i] != -1)
                lu.nyc[i] = b.nyc[i];
        lu.lu.renew();
        return true;
    }
}
