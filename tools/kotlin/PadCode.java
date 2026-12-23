package com.mandarin.bcu;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import common.battle.data.AtkDataModel;
import common.battle.data.CustomEnemy;
import common.battle.data.CustomEntity;
import common.battle.data.CustomUnit;
import common.io.json.FieldOrder;
import common.pack.Identifier;
import common.pack.PackData;
import common.pack.PackData.UserPack;
import common.pack.UserProfile;
import common.util.Data;
import common.util.lang.MultiLangCont;
import common.util.stage.Music;
import common.util.stage.SCDef;
import common.util.stage.Stage;
import common.util.unit.AbEnemy;
import common.util.unit.Enemy;
import common.util.unit.Form;
import common.util.unit.Trait;
import common.util.unit.Unit;

/** 적, 아군, 스테이지를 글로 적은 코드. 사람이 고치는 코드와 AI가 쓰는 코드가 같음. 화면과 상관없는 부분만 모음 */
public final class PadCode {
    private PadCode() {}

    /** 특수능력과 그 값의 한국어 이름 */
    public interface Names {
        String proc(int i);

        String field(int i, String path);

        String tip(int i);
    }

    public static Names names;

    public static final int ENEMY = 0, UNIT = 1, STAGE = 2;
    public static final String[] KINDS = { "적", "아군", "스테이지" };

    public static final int[] TRAIT_IDS = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 13, 14, 15 };
    public static final String[] TRAITS = { "빨간 적", "떠있는 적", "검은 적", "메탈 적", "천사", "에일리언", "좀비", "악마", "고대종", "속성 없음(하얀 적)", "초생명체", "초수", "초현자", "초빌런" };
    public static final int[] ABI_IDS = { Data.AB_GOOD, Data.AB_RESIST, Data.AB_RESISTS, Data.AB_MASSIVE, Data.AB_MASSIVES, Data.AB_ONLY, Data.AB_METALIC, Data.AB_GLASS, Data.AB_GHOST, Data.AB_WAVES,
            Data.AB_CSUR, Data.AB_ZKILL, Data.AB_CKILL, Data.AB_BAKILL, Data.AB_SKILL, Data.AB_VKILL, Data.AB_WKILL, Data.AB_EKILL, Data.AB_SNIPERI, Data.AB_TIMEI, Data.AB_THEMEI, Data.AB_IMUSW };
    public static final String[] ABIS = { "엄청 강하다", "맷집이 좋다", "초 맷집이 좋다", "초 데미지", "극 데미지", "대상만 공격", "메탈(크리티컬만 통함)", "한 번 공격하면 사라짐", "공격받지 않음", "파동 스토퍼",
            "열파 카운터", "좀비 킬러", "영혼 공격", "초생명체 특효", "초현자 특효", "초빌런 특효", "마녀 킬러", "사도 킬러", "스냥이퍼 무효", "시간 정지 무효", "배경 변경 무효", "보스 충격파 무효" };

    // ---- 쓸 수 있는 줄

    private static final int NUM = 0, TIME = 1, BOOL = 2;

    /** 코드 한 줄. tip은 줄 끝에, more는 설명 칸에 보임 */
    private static final class Key<T> {
        final String name, tip, more;
        final int kind, min, max;
        final ToIntFunction<T> get;
        final ObjIntConsumer<T> set;

        Key(String name, int kind, int min, int max, ToIntFunction<T> get, ObjIntConsumer<T> set, String tip, String more) {
            this.name = name;
            this.kind = kind;
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
            this.tip = tip;
            this.more = more;
        }
    }

    private static final int BIG = Integer.MAX_VALUE;

    private static final List<Key<CustomEntity>> BODY = Arrays.asList(
            new Key<>("체력", NUM, 1, BIG, d -> d.hp, (d, v) -> d.hp = v, "0이 되면 쓰러져요", "높을수록 오래 버텨요. 스테이지에서 체력 배율을 곱한 값이 진짜 체력이 돼요."),
            new Key<>("속도", NUM, 0, 1000, d -> d.speed, (d, v) -> d.speed = v, "클수록 빨리 걸어요", "멍뭉이는 5, 고양이는 10이에요. 0이면 움직이지 않아요."),
            new Key<>("넉백", NUM, 0, 100000, d -> d.hb, (d, v) -> d.hb = v, "쓰러질 때까지 밀려나는 횟수", "체력을 이 횟수로 나눈 만큼 닳을 때마다 뒤로 밀려나요. 1이면 쓰러질 때까지 밀리지 않아요."),
            new Key<>("사거리", NUM, 0, 100000, d -> d.range, (d, v) -> d.range = v, "상대가 이 거리 안에 오면 공격해요", "고양이는 140, 멍뭉이는 110이에요. 400이 넘으면 멀리서 때리는 캐릭터예요."),
            new Key<>("공격 간격", TIME, 0, 100000, d -> d.tba, (d, v) -> d.tba = v, "공격한 뒤 쉬는 시간", "작을수록 자주 때려요. 30이 1초예요. 2초처럼 적어도 돼요."),
            new Key<>("공격 제한", NUM, -1, 100000, d -> d.loop, (d, v) -> d.loop = v, "공격할 수 있는 횟수. -1은 끝없이", "3이면 세 번 공격한 뒤 더는 공격하지 않아요."),
            new Key<>("몸 너비", NUM, 0, 100000, d -> d.width, (d, v) -> d.width = v, "맞는 범위의 크기", "크면 뒤에 있어도 범위 공격에 잘 맞아요. 보통 320이에요."));

    private static final List<Key<CustomEntity>> FOE = Arrays.asList(
            new Key<>("돈", NUM, 0, 1000000, d -> ((CustomEnemy) d).drop, (d, v) -> ((CustomEnemy) d).drop = v, "쓰러뜨리면 받는 돈", "크면 쓰러뜨릴수록 고양이를 더 많이 낼 수 있어서 쉬워져요."),
            new Key<>("별", NUM, 0, 4, d -> ((CustomEnemy) d).star, (d, v) -> ((CustomEnemy) d).star = v, "스타 에일리언의 별 수", "에일리언 속성일 때만 뜻이 있어요. 보통은 0이에요."));

    private static final List<Key<CustomEntity>> ALLY = Arrays.asList(
            new Key<>("비용", NUM, 0, 1000000, d -> ((CustomUnit) d).price, (d, v) -> ((CustomUnit) d).price = v, "출격할 때 드는 돈", "1장 기준 가격이에요. 실제 전투에서는 1.5배에서 2배가 돼요."),
            new Key<>("재생산", TIME, 0, 100000, d -> ((CustomUnit) d).resp, (d, v) -> ((CustomUnit) d).resp = v, "다시 낼 수 있을 때까지의 시간", "연구력을 적용하기 전 시간이라 실제로는 더 짧아요."));

    private static final List<Key<AtkDataModel>> HIT = Arrays.asList(
            new Key<>("공격력", NUM, -100000000, BIG, a -> a.atk, (a, v) -> a.atk = v, "한 번 맞을 때의 피해", "공격이 여러 개면 차례로 모두 맞아요."),
            new Key<>("준비", TIME, 0, 100000, a -> a.pre, (a, v) -> a.pre = v, "공격을 시작하고 맞을 때까지", "작을수록 바로 때려요. 두 번째 공격부터는 앞 공격이 맞은 뒤의 시간이에요."),
            new Key<>("범위", BOOL, 0, 1, a -> a.range ? 1 : 0, (a, v) -> a.range = v == 1, "예면 여럿을 함께 때려요", "아니요면 맨 앞 하나만 맞아요."),
            new Key<>("맞는 시작", NUM, -100000, 100000, a -> a.ld0, (a, v) -> a.ld0 = v, "원거리 공격이 닿기 시작하는 거리", "시작과 끝이 모두 0이면 보통 공격이에요. 시작이 0보다 작으면 뒤에 있는 상대도 맞아요."),
            new Key<>("맞는 끝", NUM, -100000, 100000, a -> a.ld1, (a, v) -> a.ld1 = v, "원거리 공격이 닿는 끝 거리", "사거리보다 크면 뒤쪽 상대까지 맞아요."));

    private static final List<Key<Stage>> FIELD = Arrays.asList(
            new Key<>("성 체력", NUM, 1, BIG, s -> s.health, (s, v) -> s.health = v, "이만큼 때리면 이겨요", "적 성의 체력이에요. 크면 오래 걸려요."),
            new Key<>("길이", NUM, 2000, 30000, s -> s.len, (s, v) -> s.len = v, "두 성 사이의 거리", "길면 적이 오는 데 오래 걸려서 준비할 시간이 많아요. 보통 4000쯤이에요."),
            new Key<>("최대 적", NUM, 1, 50, s -> s.max, (s, v) -> s.max = v, "한꺼번에 나와 있을 수 있는 적 수", "이만큼 나와 있으면 하나가 쓰러질 때까지 새 적이 나오지 않아요."),
            new Key<>("최소 간격", TIME, 1, 100000, s -> s.minSpawn, (s, v) -> s.minSpawn = v, "적과 적 사이의 가장 짧은 시간", ""),
            new Key<>("최대 간격", TIME, 1, 100000, s -> s.maxSpawn, (s, v) -> s.maxSpawn = v, "적과 적 사이의 가장 긴 시간", ""),
            new Key<>("배경", NUM, 0, 100000, s -> s.bg == null ? 0 : s.bg.id, (s, v) -> {
                if (s.bg == null || s.bg.id != v)
                    s.bg = new Identifier<>(Identifier.DEF, common.util.pack.Background.class, v);
            }, "배경 번호", "냥시뮬에 있는 배경 번호예요."),
            new Key<>("음악", NUM, 0, 100000, s -> s.mus0 == null ? 0 : s.mus0.id, (s, v) -> {
                if (s.mus0 == null || s.mus0.id != v)
                    s.mus0 = new Identifier<>(Identifier.DEF, Music.class, v);
            }, "음악 번호", "냥시뮬에 있는 음악 번호예요."),
            new Key<>("컨티뉴 금지", BOOL, 0, 1, s -> s.non_con ? 1 : 0, (s, v) -> s.non_con = v == 1, "예면 졌을 때 이어 할 수 없어요", ""),
            new Key<>("보스가 성을 지킴", BOOL, 0, 1, s -> s.bossGuard ? 1 : 0, (s, v) -> s.bossGuard = v == 1, "예면 보스가 있는 동안 성이 안 다쳐요", ""));

    private static final List<Key<SCDef.Line>> COME = Arrays.asList(
            new Key<>("체력 배율", NUM, 1, 100000000, l -> l.multiple, (l, v) -> l.multiple = v, "100이 원래 체력", "300이면 원래 체력의 3배예요."),
            new Key<>("공격력 배율", NUM, 1, 100000000, l -> l.mult_atk, (l, v) -> l.mult_atk = v, "100이 원래 공격력", ""),
            new Key<>("마리", NUM, 0, 100000, l -> l.number, (l, v) -> l.number = v, "몇 마리 나오는지. 0은 끝없이", ""),
            new Key<>("처음", TIME, 0, 1000000, l -> Math.abs(l.spawn_0), (l, v) -> {
                if (Math.abs(l.spawn_0) != v) {
                    l.spawn_0 = l.spawn_0 < 0 ? -v : v;
                    l.spawn_1 = 0;
                }
            }, "처음 나오는 시간", "30이 1초예요. 10초처럼 적어도 돼요. 전투를 시작할 때부터 세요. 아래 '성을 친 뒤부터'가 예면 성 체력 조건이 맞은 때부터 세요."),
            new Key<>("성을 친 뒤부터", BOOL, 0, 1, l -> l.spawn_0 < 0 ? 1 : 0, (l, v) -> l.spawn_0 = v == 1 ? -Math.max(1, Math.abs(l.spawn_0)) : Math.abs(l.spawn_0), "예면 성 체력 조건이 맞은 때부터 시간을 세요", "성 체력 조건 = 99, 처음 = 5초와 함께 쓰면 성을 치고 5초 뒤에 나와요."),
            new Key<>("다시 최소", TIME, 0, 1000000, l -> l.respawn_0, (l, v) -> l.respawn_0 = v, "다음 마리가 나오는 가장 짧은 시간", ""),
            new Key<>("다시 최대", TIME, 0, 1000000, l -> l.respawn_1, (l, v) -> l.respawn_1 = v, "다음 마리가 나오는 가장 긴 시간", ""),
            new Key<>("성 체력 조건", NUM, 0, 100000000, l -> l.castle_0, (l, v) -> l.castle_0 = v, "적 성 체력이 이 % 이하일 때 나와요", "100이면 처음부터 나와요. 95면 성을 조금 때렸을 때 나와서 보스에 좋아요. 0이면 이 적이 성이 돼요."),
            new Key<>("처치 조건", NUM, 0, 100000, l -> l.kill_count, (l, v) -> l.kill_count = v, "적을 이만큼 쓰러뜨린 뒤 나와요", "0이면 상관없이 나와요."),
            new Key<>("보스", NUM, 0, 2, l -> l.boss, (l, v) -> l.boss = v, "0 아니요, 1 보스, 2 화면도 흔들림", "보스는 나올 때 아군을 모두 밀어내요."));

    // ---- 코드 읽기

    private static final class Val {
        final int line;
        final String key, v;

        Val(int line, String key, String v) {
            this.line = line;
            this.key = key;
            this.v = v;
        }
    }

    private static final class Sec {
        final int line;
        final String head;
        final Map<String, Val> vals = new LinkedHashMap<>();

        Sec(int line, String head) {
            this.line = line;
            this.head = head;
        }
    }

    /** 코드를 확인한 결과. errors가 비어 있을 때만 바뀜 */
    public static final class Result {
        public final List<String> errors = new ArrayList<>();
        /** 첫 번째 잘못이 있는 줄. 0부터 셈 */
        public int bad = -1;
        public String name;
        /** 크기(%)와 몸 색. 적혀 있지 않으면 null, 색 0은 색 없음 */
        public Integer size, color;
        private final List<Runnable> run = new ArrayList<>();

        private void err(int line, String s) {
            if (bad < 0)
                bad = line;
            errors.add((line + 1) + "번째 줄: " + s);
        }

        public boolean ok() {
            return errors.isEmpty();
        }

        public String text() {
            return String.join("\n", errors.size() > 8 ? errors.subList(0, 8) : errors);
        }
    }

    private static String flat(String s) {
        return s.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private static final Pattern NOTE = Pattern.compile("(^|\\s)#(?![0-9A-Fa-f]{6}(\\s|$)).*$");

    /** 설명(#)을 뺀 부분 */
    public static String bare(String line) {
        return NOTE.matcher(line).replaceFirst("").trim();
    }

    private static List<Sec> parse(String text, Result r) {
        List<Sec> ans = new ArrayList<>();
        Sec now = new Sec(0, "");
        ans.add(now);
        String[] ls = text.split("\n", -1);
        for (int i = 0; i < ls.length; i++) {
            String s = bare(ls[i]);
            if (s.isEmpty() || s.startsWith("```") || s.startsWith("==="))
                continue;
            if (s.startsWith("[")) {
                int e = s.indexOf(']');
                if (e < 0) {
                    r.err(i, "] 로 닫아 주세요");
                    continue;
                }
                ans.add(now = new Sec(i, s.substring(1, e).trim()));
                continue;
            }
            int e = s.indexOf('=');
            if (e < 1) {
                r.err(i, "'이름 = 값' 모양으로 적어 주세요");
                continue;
            }
            String k = s.substring(0, e).trim();
            if (now.vals.containsKey(flat(k)))
                r.err(i, "'" + k + "' 줄이 두 번 있어요");
            now.vals.put(flat(k), new Val(i, k, s.substring(e + 1).trim()));
        }
        return ans;
    }

    private static final Pattern NUMBER = Pattern.compile("([+-]?[0-9]*\\.?[0-9]+)(만|억|천)?(초|프레임|%|원|마리|번|개)?");

    /** 숫자를 읽음. 5만, 1.5초, 30%처럼 적어도 됨 */
    private static Integer number(Val v, int kind, int min, int max, Result r) {
        return number(v, kind, min, max, null, r);
    }

    /** now: 지금 값. 정해진 범위 밖이어도 바꾸지 않았으면 그대로 둠 */
    private static Integer number(Val v, int kind, int min, int max, Integer now, Result r) {
        String s = flat(v.v).replace(",", "");
        if (kind == BOOL) {
            if (s.equals("예") || s.equals("네") || s.equals("true") || s.equals("1"))
                return 1;
            if (s.equals("아니요") || s.equals("아니오") || s.equals("false") || s.equals("0"))
                return 0;
            r.err(v.line, "'" + v.key + "'은(는) 예 또는 아니요로 적어 주세요");
            return null;
        }
        if (s.equals("무한") || s.equals("무제한"))
            s = min == -1 ? "-1" : "0";
        if (v.key.equals("보스") && (s.equals("예") || s.equals("아니요")))
            s = s.equals("예") ? "1" : "0";
        Matcher m = NUMBER.matcher(s);
        if (!m.matches()) {
            r.err(v.line, "'" + v.key + "'에는 숫자가 필요해요: " + v.v);
            return null;
        }
        double d = Double.parseDouble(m.group(1));
        if (m.group(2) != null)
            d *= m.group(2).equals("만") ? 1e4 : m.group(2).equals("억") ? 1e8 : 1e3;
        if ("초".equals(m.group(3))) {
            if (kind != TIME) {
                r.err(v.line, "'" + v.key + "'은(는) 시간이 아니에요");
                return null;
            }
            d *= 30;
        }
        if (now != null && Math.round(d) == now)
            return now;
        if (d < min || d > max) {
            r.err(v.line, "'" + v.key + "'은(는) " + min + "부터 " + (max == BIG ? "21억" : max) + "까지예요");
            return null;
        }
        return (int) Math.round(d);
    }

    private static <T> void keys(Sec s, List<Key<T>> all, java.util.function.Supplier<T> to, Result r) {
        for (Key<T> k : all) {
            Val v = s.vals.remove(flat(k.name));
            if (v == null)
                continue;
            Integer now;
            try {
                now = k.get.applyAsInt(to.get());
            } catch (IndexOutOfBoundsException e) {
                now = null;
            }
            Integer n = number(v, k.kind, k.min, k.max, now, r);
            if (n == null || (n.equals(now)))
                continue;
            if (k.name.equals("배경") && UserProfile.getBCData().bgs.get(n) == null)
                r.err(v.line, n + "번 배경은 없어요");
            else if (k.name.equals("음악") && UserProfile.getBCData().musics.get(n) == null)
                r.err(v.line, n + "번 음악은 없어요");
            else
                r.run.add(() -> k.set.accept(to.get(), n));
        }
    }

    private static void rest(Sec s, Result r) {
        for (Val v : s.vals.values())
            r.err(v.line, "'" + v.key + "'은(는) 모르는 이름이에요");
    }

    private static List<Integer> pickAll(Val v, String[] all, Result r) {
        List<Integer> ans = new ArrayList<>();
        String s = flat(v.v);
        if (s.isEmpty() || s.equals("없음"))
            return ans;
        for (String x : v.v.split(",")) {
            String q = flat(x);
            if (q.isEmpty())
                continue;
            int hit = -1;
            for (int i = 0; i < all.length && hit < 0; i++)
                if (flat(all[i]).equals(q))
                    hit = i;
            // 괄호 안 설명이나 끝의 '적'은 빼고 적어도 됨
            for (int i = 0; i < all.length && hit < 0; i++) {
                String t = flat(all[i]).replaceAll("\\(.*\\)", "");
                if (t.equals(q) || t.equals(q + "적") || (t + "적").equals(q))
                    hit = i;
            }
            if (hit < 0)
                r.err(v.line, "'" + x.trim() + "'은(는) 없어요. 쓸 수 있는 것: " + String.join(", ", all));
            else if (!ans.contains(hit))
                ans.add(hit);
        }
        return ans;
    }

    // ---- 캐릭터 가리키기

    /** 적 3, 아군 12-3, 내 적 0, 새 적 1 또는 이름으로 캐릭터를 찾음 */
    public static final class Refs {
        final UserPack pack;
        /** AI가 한꺼번에 만든 새 캐릭터 */
        public final List<Enemy> freshEnemies = new ArrayList<>();

        public Refs(UserPack pack) {
            this.pack = pack;
        }

        private static final Pattern REF = Pattern.compile("(내|새)?(적|아군)([a-z0-9]+:)?([0-9]+)(?:-([0-9]+))?(?:[^0-9].*)?");

        public Object find(String s) {
            Matcher m = REF.matcher(flat(s));
            if (m.matches()) {
                int n = Integer.parseInt(m.group(4).length() > 6 ? "999999" : m.group(4));
                boolean foe = m.group(2).equals("적");
                if ("새".equals(m.group(1)))
                    return foe && n >= 1 && n <= freshEnemies.size() ? freshEnemies.get(n - 1) : null;
                PackData p = m.group(3) != null ? UserProfile.getPack(m.group(3).substring(0, m.group(3).length() - 1)) : "내".equals(m.group(1)) ? pack : UserProfile.getBCData();
                if (p == null)
                    return null;
                if (foe)
                    return p.enemies.get(n);
                Unit u = p.units.get(n);
                if (u == null)
                    return null;
                int f = m.group(5) == null ? 1 : Integer.parseInt(m.group(5).length() > 3 ? "99" : m.group(5));
                return f >= 1 && f <= u.forms.length ? u.forms[f - 1] : null;
            }
            String q = flat(s);
            if (q.length() < 2)
                return null;
            Object near = null;
            int best = 999;
            for (PackData p : new PackData[] { pack, UserProfile.getBCData() }) {
                for (Enemy e : p.enemies.getList()) {
                    String n = flat(nameOf(e));
                    if (n.equals(q))
                        return e;
                    if (n.contains(q) && n.length() < best) {
                        best = n.length();
                        near = e;
                    }
                }
                for (Unit u : p.units.getList())
                    for (Form f : u.forms) {
                        String n = flat(nameOf(f));
                        if (n.equals(q))
                            return f;
                        if (n.contains(q) && n.length() < best) {
                            best = n.length();
                            near = f;
                        }
                    }
            }
            return near;
        }

        public String ref(Object o) {
            Identifier<?> id = o instanceof Form ? ((Form) o).unit.id : o instanceof Unit ? ((Unit) o).id : ((Enemy) o).id;
            String own = id.pack.equals(Identifier.DEF) ? "" : id.pack.equals(pack.getSID()) ? "내 " : null;
            return (own == null ? "" : own) + (o instanceof Enemy ? "적 " : "아군 ") + (own == null ? id.pack + ":" : "") + id.id + (o instanceof Form ? "-" + (((Form) o).fid + 1) : "");
        }
    }

    public static String nameOf(Object o) {
        String s = MultiLangCont.get(o);
        if (s == null || s.trim().isEmpty())
            s = o instanceof Enemy ? ((Enemy) o).names.toString() : o instanceof Form ? ((Form) o).names.toString() : o instanceof Stage ? ((Stage) o).names.toString() : "";
        if (s == null || s.trim().isEmpty())
            s = o instanceof Enemy ? "적 " + ((Enemy) o).id.id : o instanceof Form ? "아군 " + ((Form) o).unit.id.id : "이름 없음";
        return s.trim();
    }

    // ---- 특수능력

    private static final Field[] PROCS = Data.Proc.getDeclaredFields();

    public static String procName(int i) {
        String s = names == null ? null : names.proc(i);
        return s == null || s.isEmpty() ? PROCS[i].getName() : s;
    }

    private static int procOf(String s) {
        String q = flat(s);
        for (int i = 0; i < Data.PROC_TOT; i++)
            if (PROCS[i].getName().equalsIgnoreCase(q))
                return i;
        for (int i = 0; i < Data.PROC_TOT; i++)
            if (flat(procName(i)).equals(q))
                return i;
        return -1;
    }

    private static String fieldName(int i, String path) {
        String s = names == null ? null : names.field(i, path);
        return s == null || s.isEmpty() ? path : s;
    }

    private interface OnField {
        void on(String path, Field f, Object in) throws Exception;
    }

    private static void fields(Object o, String pre, OnField go) throws Exception {
        for (Field f : FieldOrder.getDeclaredFields(o.getClass())) {
            if (Modifier.isStatic(f.getModifiers()))
                continue;
            f.setAccessible(true);
            if (Data.Proc.IntType.class.isAssignableFrom(f.getType())) {
                Object in = f.get(o);
                if (in != null)
                    fields(in, f.getName() + ".", go);
            } else
                go.on(pre + f.getName(), f, o);
        }
    }

    private static boolean isTime(String f) {
        return Arrays.asList("time", "itv", "cd", "tba", "timeout", "regentime", "interval", "maxtime").contains(f);
    }

    private static void writeProc(StringBuilder b, String head, Data.Proc.ProcItem p, int i, Refs refs) {
        b.append("\n[").append(head).append(PROCS[i].getName()).append("]  # ").append(procName(i)).append('\n');
        try {
            fields(p, "", (path, f, in) -> {
                boolean deep = path.contains(".");
                String v, tip = fieldName(i, path);
                if (f.getType() == int.class) {
                    int n = f.getInt(in);
                    if (deep && n == 0)
                        return;
                    v = "" + n;
                    if (isTime(f.getName()))
                        tip += ", " + sec(n);
                } else if (f.getType() == boolean.class) {
                    if (!f.getBoolean(in))
                        return;
                    v = "예";
                } else if (f.getType().isEnum())
                    v = String.valueOf(f.get(in));
                else if (f.getType() == Identifier.class) {
                    Identifier<?> id = (Identifier<?>) f.get(in);
                    Object o = id == null ? null : Identifier.get(id);
                    if (o instanceof Enemy || o instanceof Unit) {
                        v = refs.ref(o);
                        tip = nameOf(o instanceof Unit ? ((Unit) o).forms[0] : o);
                    } else
                        v = id == null ? "없음" : "" + id.id;
                } else
                    return;
                line(b, path, v, tip);
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void readProc(Sec s, CustomEntity d, int atk, int i, Refs refs, Result r) {
        List<Object[]> sets = new ArrayList<>();
        try {
            Data.Proc.ProcItem model = (Data.Proc.ProcItem) PROCS[i].getType().getDeclaredConstructor().newInstance();
            fields(model, "", (path, f, in) -> {
                Val v = s.vals.remove(flat(path));
                if (v == null)
                    v = s.vals.remove(flat(fieldName(i, path)));
                if (v == null)
                    return;
                Object x = null;
                if (f.getType() == int.class)
                    x = number(v, isTime(f.getName()) ? TIME : NUM, f.getName().equals("prob") ? 0 : -1000000, f.getName().equals("prob") ? 100 : 100000000, r);
                else if (f.getType() == boolean.class) {
                    Integer n = number(v, BOOL, 0, 1, r);
                    x = n == null ? null : (Object) (n == 1);
                } else if (f.getType().isEnum()) {
                    for (Object c : f.getType().getEnumConstants())
                        if (c.toString().equalsIgnoreCase(v.v.trim()))
                            x = c;
                    if (x == null)
                        r.err(v.line, "쓸 수 있는 것: " + Arrays.toString(f.getType().getEnumConstants()));
                } else if (f.getType() == Identifier.class) {
                    if (flat(v.v).equals("없음"))
                        x = "none";
                    else if (model instanceof Data.Proc.SUMMON || model instanceof Data.Proc.SPIRIT) {
                        Object o = refs.find(v.v);
                        if (o == null || (model instanceof Data.Proc.SPIRIT && !(o instanceof Form)))
                            r.err(v.line, "'" + v.v + "'을(를) 찾지 못했어요");
                        else
                            x = o instanceof Form ? ((Form) o).unit.id : ((Enemy) o).id;
                    } else {
                        Integer n = number(v, NUM, 0, 100000, r);
                        Object o = n == null ? null : f.getName().equals("mus") ? UserProfile.getBCData().musics.get(n) : UserProfile.getBCData().bgs.get(n);
                        if (n != null && o == null)
                            r.err(v.line, n + "번은 없어요");
                        else if (o != null)
                            x = f.getName().equals("mus") ? new Identifier<>(Identifier.DEF, Music.class, n) : UserProfile.getBCData().bgs.get(n).id;
                    }
                }
                if (x != null)
                    sets.add(new Object[] { path, x });
            });
        } catch (Exception e) {
            r.err(s.line, "읽지 못했어요: " + e.getMessage());
        }
        rest(s, r);
        r.run.add(() -> {
            try {
                Data.Proc.ProcItem p = PadCustom.proc(d, atk, i);
                PadCustom.enable(d, p, PROCS[i].getName());
                fields(p, "", (path, f, in) -> {
                    for (Object[] x : sets)
                        if (x[0].equals(path))
                            f.set(in, "none".equals(x[1]) ? null : x[1]);
                });
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    // ---- 적과 아군

    private static String sec(int frames) {
        return String.format(Locale.US, "%.1f초", frames / 30f).replace(".0초", "초");
    }

    private static void line(StringBuilder b, String k, String v, String tip) {
        b.append(k).append(" = ").append(v);
        if (tip != null && !tip.isEmpty())
            b.append("  # ").append(tip.replace('\n', ' '));
        b.append('\n');
    }

    private static <T> void write(StringBuilder b, List<Key<T>> all, T d) {
        for (Key<T> k : all) {
            int v = k.get.applyAsInt(d);
            line(b, k.name, k.kind == BOOL ? v == 1 ? "예" : "아니요" : "" + v, (k.kind == TIME ? sec(v) + ". " : "") + k.tip);
        }
    }

    /** 캐릭터를 코드로 적음. size는 크기(%), color는 몸 색(0이면 없음) */
    public static String write(CustomEntity d, String name, int size, int color, Refs refs) {
        StringBuilder b = new StringBuilder();
        boolean unit = d instanceof CustomUnit;
        line(b, "이름", name, "");
        line(b, "크기", "" + size, "몸 크기. 두 배로 적으면 두 배로 커져요");
        line(b, "몸 색", color == 0 ? "없음" : String.format("#%06X", color & 0xFFFFFF), "하얀 곳이 이 색이 돼요. #빨강초록파랑");
        write(b, BODY, d);
        write(b, unit ? ALLY : FOE, d);
        List<String> t = new ArrayList<>(), a = new ArrayList<>();
        for (int i = 0; i < TRAITS.length; i++)
            if (has(d, TRAIT_IDS[i]))
                t.add(TRAITS[i]);
        for (int i = 0; i < ABIS.length; i++)
            if ((d.abi & ABI_IDS[i]) != 0)
                a.add(ABIS[i]);
        line(b, unit ? "대상" : "속성", t.isEmpty() ? "없음" : String.join(", ", t), unit ? "능력이 통하는 적" : "이 적의 종류");
        line(b, "능력", a.isEmpty() ? "없음" : String.join(", ", a), "켜고 끄는 능력");
        for (int i = 0; i < d.atks.length; i++) {
            b.append("\n[공격 ").append(i + 1).append("]\n");
            write(b, HIT, d.atks[i]);
        }
        for (int i = 0; i < Data.PROC_TOT; i++)
            if (d.common || d.rep.proc.sharable(i)) {
                if (d.rep.proc.getArr(i).exists())
                    writeProc(b, "특수능력 ", d.rep.proc.getArr(i), i, refs);
            } else
                for (int k = 0; k < d.atks.length; k++)
                    if (d.atks[k].proc.getArr(i).exists())
                        writeProc(b, "공격 " + (k + 1) + " 특수능력 ", d.atks[k].proc.getArr(i), i, refs);
        return b.toString();
    }

    private static boolean has(CustomEntity d, int trait) {
        for (Trait t : d.traits)
            if (t.id.pack.equals(Identifier.DEF) && t.id.id == trait)
                return true;
        return false;
    }

    private static final Pattern ATTACK = Pattern.compile("공격([0-9]{1,3})"), PROC = Pattern.compile("(?:공격([0-9]{1,3}))?특수능력(.+)");

    /** 코드를 확인하고, go이고 잘못이 없으면 d를 바꿈. 적지 않은 줄은 그대로 두고, 특수능력은 적은 것만 남김 */
    public static Result read(String text, CustomEntity d, Refs refs, boolean go) {
        Result r = new Result();
        List<Sec> all = parse(text, r);
        boolean unit = d instanceof CustomUnit;
        Sec top = all.get(0);
        Val v = top.vals.remove("이름");
        if (v != null)
            if (v.v.isEmpty())
                r.err(v.line, "이름이 비어 있어요");
            else
                r.name = v.v;
        top.vals.remove("바탕");
        if ((v = top.vals.remove("크기")) != null)
            r.size = number(v, NUM, 5, 2000, r);
        if ((v = top.vals.remove("몸색")) != null) {
            String c = flat(v.v);
            if (c.isEmpty() || c.equals("없음"))
                r.color = 0;
            else if (c.matches("#?[0-9a-f]{6}"))
                r.color = 0xFF000000 | Integer.parseInt(c.replace("#", ""), 16);
            else
                r.err(v.line, "몸 색은 #FF8800처럼 적어 주세요");
        }
        keys(top, BODY, () -> d, r);
        keys(top, unit ? ALLY : FOE, () -> d, r);
        v = top.vals.remove("대상");
        Val v2 = top.vals.remove("속성");
        if (v == null)
            v = v2;
        if (v != null) {
            List<Integer> t = pickAll(v, TRAITS, r);
            r.run.add(() -> {
                d.traits.removeIf(x -> x.id.pack.equals(Identifier.DEF) && Arrays.stream(TRAIT_IDS).anyMatch(i -> i == x.id.id));
                for (int i : t)
                    d.traits.add(UserProfile.getBCData().traits.get(TRAIT_IDS[i]));
            });
        }
        if ((v = top.vals.remove("능력")) != null) {
            List<Integer> a = pickAll(v, ABIS, r);
            r.run.add(() -> {
                for (int i : ABI_IDS)
                    d.abi &= ~i;
                for (int i : a)
                    d.abi |= ABI_IDS[i];
            });
        }
        rest(top, r);

        List<Sec> hits = new ArrayList<>(), procs = new ArrayList<>();
        List<int[]> who = new ArrayList<>();
        boolean each = false;
        for (Sec s : all.subList(1, all.size())) {
            Matcher m = ATTACK.matcher(flat(s.head));
            if (m.matches()) {
                hits.add(s);
                continue;
            }
            m = PROC.matcher(flat(s.head));
            int i = m.matches() ? procOf(m.group(2)) : -1;
            if (i < 0) {
                r.err(s.line, "[" + s.head + "]은(는) 모르는 묶음이에요");
                continue;
            }
            int k = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
            for (int[] w : who)
                if (w[0] == k && w[1] == i)
                    r.err(s.line, "[" + s.head + "]이(가) 두 번 있어요");
            each |= k > 0;
            procs.add(s);
            who.add(new int[] { k, i, s.line });
        }
        int size = hits.isEmpty() ? d.atks.length : hits.size();
        for (int[] w : who)
            if (w[0] > size)
                r.err(w[2], "공격 " + w[0] + "이(가) 없어요");
        if (hits.size() > 50)
            r.err(hits.get(50).line, "공격은 50개까지예요");
        if (!hits.isEmpty())
            r.run.add(() -> {
                while (d.atks.length < hits.size())
                    PadCustom.addAttack(d);
                while (d.atks.length > hits.size())
                    PadCustom.removeAttack(d, d.atks.length - 1);
            });
        for (int i = 0; i < hits.size(); i++) {
            final int k = i;
            Val pre = hits.get(i).vals.get("준비");
            if (i == 0 && pre != null && flat(pre.v).matches("0(초|프레임)?"))
                r.err(pre.line, "첫 공격의 준비는 1부터예요");
            keys(hits.get(i), HIT, () -> d.atks[k], r);
            rest(hits.get(i), r);
        }
        final boolean common = !each;
        r.run.add(() -> {
            try {
                for (int i = 0; i < Data.PROC_TOT; i++) {
                    if (d.rep.proc.getArr(i).exists())
                        PadCustom.disable(d, d.rep.proc.getArr(i));
                    for (AtkDataModel a : d.atks)
                        if (a.proc != d.rep.proc && a.proc.getArr(i).exists())
                            PadCustom.disable(d, a.proc.getArr(i));
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            PadCustom.setCommon(d, common);
        });
        for (int i = 0; i < procs.size(); i++) {
            int[] w = who.get(i);
            // 공격마다 다르게 정하면, 번호가 없는 능력은 모든 공격에 넣음
            boolean every = each && w[0] == 0 && !d.rep.proc.sharable(w[1]);
            for (int k = every ? 0 : Math.max(0, w[0] - 1); k < (every ? size : Math.max(1, w[0])); k++) {
                Sec s = new Sec(procs.get(i).line, procs.get(i).head);
                s.vals.putAll(procs.get(i).vals);
                readProc(s, d, k, w[1], refs, k > 0 && every ? quiet(r) : r);
            }
        }
        r.run.add(d::updateAllProc);
        return done(r, go);
    }

    /** 같은 묶음을 여러 번 읽을 때 잘못을 한 번만 보여 줌 */
    private static Result quiet(Result r) {
        Result q = new Result();
        r.run.add(() -> q.run.forEach(Runnable::run));
        return q;
    }

    private static Result done(Result r, boolean go) {
        if (go && r.ok())
            r.run.forEach(Runnable::run);
        return r;
    }

    // ---- 스테이지

    public static String write(Stage s, Refs refs) {
        StringBuilder b = new StringBuilder();
        line(b, "이름", nameOf(s), "");
        write(b, FIELD, s);
        SCDef.Line[] ls = s.data.datas;
        for (int i = 0; i < ls.length; i++) {
            b.append("\n[등장 ").append(i + 1).append("]\n");
            AbEnemy e = Identifier.get(ls[i].enemy);
            if (e instanceof Enemy)
                line(b, "적", refs.ref(e), nameOf(e));
            else
                b.append("# 여러 적 가운데 하나가 나와요\n");
            write(b, COME, ls[i]);
        }
        return b.toString();
    }

    private static final Pattern LINE = Pattern.compile("등장([0-9]{1,4})");

    /** 등장 줄은 번호로 원래 줄을 찾음. 지운 번호는 빠지고 새 번호는 더해짐 */
    public static Result read(String text, Stage st, Refs refs, boolean go) {
        Result r = new Result();
        List<Sec> all = parse(text, r);
        Sec top = all.get(0);
        Val v = top.vals.remove("이름");
        if (v != null)
            if (v.v.isEmpty())
                r.err(v.line, "이름이 비어 있어요");
            else
                r.name = v.v;
        keys(top, FIELD, () -> st, r);
        rest(top, r);
        SCDef.Line[] old = st.data.datas;
        List<SCDef.Line> ls = new ArrayList<>();
        List<Integer> used = new ArrayList<>();
        for (Sec s : all.subList(1, all.size())) {
            Matcher m = LINE.matcher(flat(s.head));
            if (!m.matches()) {
                r.err(s.line, "[" + s.head + "]은(는) 모르는 묶음이에요. [등장 1]처럼 적어 주세요");
                continue;
            }
            int n = Integer.parseInt(m.group(1)) - 1;
            boolean keep = n >= 0 && n < old.length && !used.contains(n);
            used.add(n);
            SCDef.Line l = keep ? old[n].clone() : blank();
            v = s.vals.remove("적");
            if (v != null) {
                Object o = refs.find(v.v);
                if (o instanceof Enemy)
                    l.enemy = ((Enemy) o).id;
                else
                    r.err(v.line, "'" + v.v + "' 적을 찾지 못했어요");
            } else if (!keep)
                r.err(s.line, "어떤 적인지 '적 = 적 0'처럼 적어 주세요");
            int a = l.respawn_0, b = l.respawn_1;
            keys(s, COME, () -> l, r);
            r.run.add(() -> {
                if (l.respawn_0 != a || l.respawn_1 != b)
                    l.respawn_1 = Math.max(l.respawn_0, l.respawn_1);
            });
            rest(s, r);
            ls.add(l);
        }
        r.run.add(() -> {
            st.data.datas = ls.toArray(new SCDef.Line[0]);
            st.maxSpawn = Math.max(st.minSpawn, st.maxSpawn);
        });
        return done(r, go);
    }

    private static SCDef.Line blank() {
        SCDef.Line l = new SCDef.Line();
        l.number = 1;
        l.multiple = l.mult_atk = l.castle_0 = 100;
        l.respawn_0 = l.respawn_1 = 60;
        l.layer_1 = 9;
        return l;
    }

    // ---- 여러 개를 한꺼번에

    /** 새로 만들 것 하나. kind는 적, 아군, 스테이지 */
    public static final class Block {
        public final int kind;
        public final String text;

        Block(int kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    /** '=== 적'처럼 나눈 코드를 하나씩 나눔. 앞뒤의 다른 말은 버림. 줄 번호가 맞도록 앞은 빈 줄로 채움 */
    public static List<Block> split(String text) {
        List<Block> ans = new ArrayList<>();
        int kind = -1;
        StringBuilder b = new StringBuilder();
        String[] ls = (text + "\n===").split("\n");
        for (int i = 0; i < ls.length; i++) {
            String s = bare(ls[i]);
            boolean end = s.startsWith("```") && b.toString().trim().length() > 0;
            if (s.startsWith("===") || end) {
                if (kind >= 0)
                    ans.add(new Block(kind, b.toString()));
                b.setLength(0);
                for (int k = 0; k <= i; k++)
                    b.append('\n');
                String k = flat(s.replace("=", ""));
                kind = end ? -1 : k.startsWith("적") ? ENEMY : k.startsWith("아군") ? UNIT : k.startsWith("스테이지") ? STAGE : -1;
            } else
                b.append(s.startsWith("```") ? "" : ls[i]).append('\n');
        }
        return ans;
    }

    /** 바탕이 되는 캐릭터. 적혀 있지 않거나 없는 캐릭터면 null */
    public static Object base(String text, Refs refs) {
        for (String l : text.split("\n")) {
            String s = bare(l);
            int e = s.indexOf('=');
            if (e > 0 && flat(s.substring(0, e)).equals("바탕"))
                return refs.find(s.substring(e + 1));
        }
        return null;
    }

    /** 새로 만들기 전에 모두 확인함 */
    public static Result check(List<Block> all, UserPack pack) {
        Result sum = new Result();
        if (all.isEmpty())
            sum.err(0, "'=== 적'처럼 무엇을 만들지 적어 주세요");
        Refs refs = new Refs(pack);
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < all.size(); i++) {
                Block x = all.get(i);
                if ((x.kind == STAGE) != (pass == 1))
                    continue;
                Result r;
                if (x.kind == STAGE)
                    r = read(x.text, new Stage(PadCustom.map(pack)), refs, false);
                else {
                    Object o = base(x.text, refs);
                    if (o == null) {
                        sum.err(baseLine(x.text), "'바탕 = 적 0'처럼 바탕 캐릭터를 적어 주세요");
                        if (x.kind == ENEMY)
                            refs.freshEnemies.add(UserProfile.getBCData().enemies.get(0));
                        continue;
                    }
                    CustomEntity d = x.kind == ENEMY ? new CustomEnemy() : new CustomUnit();
                    if (d instanceof CustomEnemy)
                        ((CustomEnemy) d).pack = o instanceof Enemy ? (Enemy) o : UserProfile.getBCData().enemies.get(0);
                    else
                        ((CustomUnit) d).pack = o instanceof Form ? (Form) o : UserProfile.getBCData().units.get(0).forms[0];
                    d.importData(o instanceof Enemy ? ((Enemy) o).de : ((Form) o).du);
                    r = read(x.text, d, refs, false);
                    if (x.kind == ENEMY)
                        refs.freshEnemies.add(o instanceof Enemy ? (Enemy) o : UserProfile.getBCData().enemies.get(0));
                }
                sum.errors.addAll(r.errors);
                if (r.bad >= 0 && (sum.bad < 0 || r.bad < sum.bad))
                    sum.bad = r.bad;
            }
        return sum;
    }

    private static int baseLine(String text) {
        String[] ls = text.split("\n");
        int first = 0;
        for (int i = ls.length - 1; i >= 0; i--) {
            if (flat(bare(ls[i])).startsWith("바탕="))
                return i;
            if (!bare(ls[i]).isEmpty())
                first = i;
        }
        return first;
    }

    // ---- 설명

    private static <T> void manual(StringBuilder b, List<Key<T>> all) {
        for (Key<T> k : all)
            b.append(k.name).append(k.kind == TIME ? " (시간)" : k.kind == BOOL ? " (예/아니요)" : "").append(": ").append(k.tip).append(k.more.isEmpty() ? "" : ". " + k.more).append('\n');
    }

    /** 쓸 수 있는 모든 줄의 설명 */
    public static String manual(int kind) {
        StringBuilder b = new StringBuilder("한 줄에 하나씩 '이름 = 값'으로 적어요. # 뒤는 설명이라서 지워도 돼요.\n시간은 30이 1초예요. 1.5초처럼 적어도 돼요. 큰 수는 5만처럼 적어도 돼요.\n\n");
        if (kind == STAGE) {
            manual(b, FIELD);
            b.append("\n[등장 1], [등장 2]...: 나오는 적. 묶음을 지우면 그 적이 안 나오고, 새 번호로 더 적으면 늘어나요.\n적: 적 0(멍뭉이)처럼 번호로 적거나 이름으로 적어요. 내가 만든 적은 '내 적 0'이에요.\n");
            manual(b, COME);
            return b.toString();
        }
        b.append("이름: 게임에 보이는 이름\n크기: 몸 크기(%). 새로 만들 때는 100이 바탕 캐릭터 크기, 고칠 때는 지금 수가 기준\n몸 색: 하얀 곳에 입힐 색. #FF0000은 빨강, 없음은 원래 색\n");
        manual(b, BODY);
        manual(b, kind == ENEMY ? FOE : ALLY);
        b.append(kind == ENEMY ? "속성" : "대상").append(": ").append(String.join(", ", TRAITS)).append("\n능력: ").append(String.join(", ", ABIS));
        b.append("\n\n[공격 1], [공격 2]...: 차례로 맞는 공격. 묶음을 더 적으면 연속 공격이 돼요.\n");
        manual(b, HIT);
        b.append("\n[특수능력 이름]: 적은 능력만 켜져요. 묶음을 지우면 꺼져요. [공격 1 특수능력 이름]은 그 공격에만 붙어요.\n");
        for (int i = 0; i < Data.PROC_TOT; i++)
            b.append(PROCS[i].getName()).append(": ").append(procName(i)).append(" (").append(fieldList(i, ", ", true)).append(")\n");
        return b.toString();
    }

    private static String fieldList(int i, String gap, boolean korean) {
        List<String> ls = new ArrayList<>();
        try {
            fields(PROCS[i].getType().getDeclaredConstructor().newInstance(), "", (path, f, in) -> {
                String n = fieldName(i, path);
                ls.add(path + (korean && !n.equals(path) ? " " + n : ""));
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return String.join(gap, ls);
    }

    private static <T> String about(List<Key<T>> all, String key) {
        for (Key<T> k : all)
            if (flat(k.name).equals(key))
                return k.name + "\n" + k.tip + "." + (k.more.isEmpty() ? "" : "\n" + k.more) + (k.kind == BOOL ? "" : "\n쓸 수 있는 값: " + k.min + "부터 " + (k.max == BIG ? "21억" : k.max) + "까지");
        return null;
    }

    /** n번째 줄이 게임에서 무엇을 하는지 */
    public static String explain(String text, int n, int kind) {
        String[] ls = text.split("\n", -1);
        if (n < 0 || n >= ls.length)
            return "";
        String head = "", s = bare(ls[n]);
        for (int i = n; i >= 0 && head.isEmpty(); i--) {
            String x = bare(ls[i]);
            if (x.startsWith("===") && i != n)
                break;
            if (x.startsWith("[") && x.contains("]"))
                head = flat(x.substring(1, x.indexOf(']')));
        }
        Matcher m = PROC.matcher(head);
        int proc = m.matches() ? procOf(m.group(2)) : -1;
        if (s.isEmpty())
            return "줄을 누르면 그 줄이 하는 일을 알려 줘요.";
        if (s.startsWith("["))
            if (proc >= 0) {
                String t = names == null ? "" : names.tip(proc);
                return procName(proc) + "\n" + (t == null || t.isEmpty() ? "" : t + "\n") + "쓸 수 있는 줄:\n" + fieldList(proc, "\n", true) + "\n\n이 묶음을 지우면 능력이 꺼져요.";
            } else if (ATTACK.matcher(head).matches())
                return "공격\n이 순서대로 맞아요. 묶음을 복사해서 번호를 바꾸면 연속 공격이 돼요.";
            else if (LINE.matcher(head).matches())
                return "나오는 적\n묶음을 지우면 안 나와요. 복사해서 새 번호를 붙이면 하나 더 나와요.";
            else
                return "모르는 묶음이에요.";
        if (s.startsWith("==="))
            return "새로 만들 것\n이 줄부터 아래가 하나예요. === 적, === 아군, === 스테이지로 나눠서 여러 개를 한꺼번에 만들 수 있어요.";
        int e = s.indexOf('=');
        if (e < 1)
            return "'이름 = 값' 모양으로 적어요.";
        String k = flat(s.substring(0, e)), a = null;
        if (proc >= 0) {
            final String[] hit = { null };
            try {
                fields(PROCS[proc].getType().getDeclaredConstructor().newInstance(), "", (path, f, in) -> {
                    if (flat(path).equals(k) || flat(fieldName(proc, path)).equals(k))
                        hit[0] = procName(proc) + "\n" + fieldName(proc, path) + (isTime(f.getName()) ? "\n시간이에요. 30이 1초예요." : f.getName().equals("prob") ? "\n이 능력이 나올 확률(%)이에요. 100이면 늘 나와요." : "");
                });
            } catch (Exception x) {
                x.printStackTrace();
            }
            a = hit[0];
        } else if (ATTACK.matcher(head).matches())
            a = about(HIT, k);
        else if (LINE.matcher(head).matches())
            a = k.equals("적") ? "적\n누가 나오는지예요. 적 0(멍뭉이)처럼 번호로 적거나 이름으로 적어요. 내가 만든 적은 '내 적 0'이에요." : about(COME, k);
        else if (kind == STAGE)
            a = about(FIELD, k);
        else {
            a = about(BODY, k);
            if (a == null)
                a = about(kind == ENEMY ? FOE : ALLY, k);
            if (k.equals("바탕"))
                a = "바탕\n이 캐릭터의 그림과 동작을 써요. 적지 않은 능력치도 이 캐릭터와 같아요.";
            if (k.equals("크기"))
                a = "크기\n몸 크기(%)예요. 지금 수의 두 배를 적으면 두 배로 커져요. 새로 만들 때는 100이 바탕 캐릭터의 크기예요. 맞는 범위는 그대로예요.";
            if (k.equals("몸색"))
                a = "몸 색\n하얀 곳에 입힐 색이에요. #FF0000은 빨강, #00FF00은 초록, #0000FF는 파랑이고, 없음은 원래 색이에요.";
            if (k.equals("대상") || k.equals("속성"))
                a = (kind == UNIT ? "대상\n이 아군의 능력이 통하는 적이에요." : "속성\n이 적의 종류예요. 아군이 가진 대상과 같으면 능력이 통해요.") + "\n쉼표로 여러 개를 적어요.\n\n" + String.join("\n", TRAITS);
            if (k.equals("능력"))
                a = "능력\n켜고 끄는 능력이에요. 쉼표로 여러 개를 적어요.\n\n" + String.join("\n", ABIS);
        }
        if (k.equals("이름"))
            a = "이름\n게임에 보이는 이름이에요.";
        return a == null ? "모르는 이름이에요. 설명서를 보고 고쳐 주세요." : a;
    }
}
