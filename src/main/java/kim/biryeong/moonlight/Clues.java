package kim.biryeong.moonlight;

import static kim.biryeong.moonlight.Puzzle.MARK;

/** Read the current observations. Clues never drive a dial or test a winning dial sequence. */
final class Clues {
    private Clues() {}

    static String ink(int color) {
        return color == 3 ? "세 빛깔이 한데 잠든 밤, 종이는 다시 희었어요." : "소리로는 꼭 닮았지요. 글자 끝을 보세요.";
    }

    static String rowMotion(LightLab before, LightLab after, int dial) {
        var lines = new java.util.StringJoiner("     ");
        for (int i = 0; i < 3; i++) {
            if (before.row[i] != after.row[i])
                lines.add(MARK[1 << i] + "  " + (before.row[i] + 1) + " → " + (after.row[i] + 1));
        }
        return Puzzle.LABEL[8][dial] + "    ·    " + lines;
    }

    static String pair(LightLab l, int i) {
        return "하늘 "
                + (l.s[i] + 1)
                + (LightLab.has(LightLab.SKY[i], l.s[i]) ? " ✦" : " ○")
                + "   /   물 "
                + (l.row[i] + 1)
                + (LightLab.has(LightLab.POOL[i], l.row[i]) ? " ✦" : " ○");
    }

    static String corners(int i) {
        return "ABCD".substring(i, i + 1) + " · " + "BCDA".substring(i, i + 1);
    }

    static String progress(LightLab l) {
        if (l.active) return l.room == 2 ? "돌 위에 빛이 맺혔어요." : "각인석에 달빛이 내려앉았어요.";
        if (l.win) return "";
        return switch (l.room) {
            case 2 -> "정원이 기억하는 빛깔   " + Integer.bitCount(l.s[0]) + " / 3";
            case 3 -> !l.split ? "" : "흙에 새긴 무늬와 만난 빛   " + l.score + " / 3";
            case 4 -> l.revealed ? "숨어 있던 무늬가 고개를 내밀었어요." : "";
            case 7 -> {
                int matches = 0;
                for (int k = 0; k < 4; k++) if (l.windowLit(k)) matches++;
                yield "같은 빛을 품은 창   " + matches + " / 4";
            }
            case 9 ->
                    "나란한 그림자   "
                            + Integer.bitCount(l.masks[0])
                            + "     ·     비스듬한 그림자   "
                            + Integer.bitCount(l.masks[1]);
            case 10 -> {
                int paths = 0;
                for (int k = 0; k < 3; k++) if (l.exitLit(k)) paths++;
                yield "문에 닿은 발걸음   " + paths + " / 3";
            }
            case 11 -> "물에 비친 답장   " + l.score + " / 5";
            default -> "";
        };
    }
}
