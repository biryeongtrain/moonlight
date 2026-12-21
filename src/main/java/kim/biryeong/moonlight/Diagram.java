package kim.biryeong.moonlight;

import static kim.biryeong.moonlight.Puzzle.MARK;

import qfx.BeamTrace;

import java.util.StringJoiner;

/** Monochrome presentation using vanilla text, fed by the same measured paths. */
final class Diagram {
    private static String marks(int[] values, int size) {
        var list = new StringJoiner("    ");
        for (int i = 0; i < size; i++) list.add(MARK[values[i]]);
        return list.toString();
    }

    private static String bits(int value, int n) {
        var line = new StringBuilder();
        for (int i = 0; i < n; i++) line.append((value & (1 << i)) == 0 ? "○ " : "● ");
        return line.toString();
    }

    private static String trace(BeamTrace t) {
        StringJoiner line = new StringJoiner(" → ");
        for (var s : t.segments()) {
            int id = s.objectId();
            if (id >= 10 && id < 17) line.add(Integer.toString(id - 9));
            if (id >= 50 && id <= 52) line.add("◎" + MARK[1 << (id - 50)]);
        }
        return line.length() == 0 ? "-" : line.toString();
    }

    static String read(LightLab l, int back, int lantern, int ink) {
        int[] s = l.s;
        return switch (l.room) {
            case 1 ->
                    "천창 → 거울 → "
                            + (l.received[0] == 7
                                    ? "◎"
                                    : new String[] {"왼쪽 벽", "기둥", "막힘", "바닥"}[s[0]])
                            + "\n\n빈 고리   ◎";
            case 2 ->  "돌에 머문 빛    " + (l.active ? MARK[s[1]] : "○") + "\n\n돌아온 무늬    " + MARK[s[0]];
            case 3 ->
                    (!l.split ? (l.crossesPrismMark() ? "세모 위에 머문 빛" : "제단  →  ×") : "각인    " + marks(l.goal, 3))
                            + "\n\n도착    " + marks(l.received, 3);
            case 5 ->
                    (l.revealed ? "물가에 남은 무늬   ≈" : "은거울   →   ?")
                            + (l.split ? "" : "\n갈라지지 않은 빛")
                            + "\n하늘   ☆ ☆     " + MARK[l.received[0]]
                            + "\n수면   ☆        " + MARK[l.received[1]];
            case 4 ->
                    l.revealed ? "은거울  →  각인   ≈\n\n도착   " + MARK[l.received[0]] : "불꽃  →  ×   은거울";
            case 6 -> "✦ 별    ○ 빈자리\n" + Clues.pair(l,0) + "\n" + Clues.pair(l,1) + "\n" + Clues.pair(l,2)
                    + "\n하늘의 별   13     25     14\n물의 별   14     23     14";
            case 7 ->
                    "A      B      C      D\n"
                            + marks(new int[] {l.color(0), l.color(1), l.color(2), l.color(3)}, 4)
                            + "\n\nAB      BC      CD      DA\n각인   "
                            + marks(l.goal, 4)
                            + "\n도착   "
                            + marks(l.received, 4);
            case 8 ->
                    (l.win ? "빛" : "빚")
                            + "     위에서부터 다섯 줄\n\n"
                            + marks(l.received, 5)
                            + "\n양끝   "
                            + MARK[l.received[5]]
                            + "    "
                            + MARK[l.received[6]]
                            + "\n등불  "
                            + MARK[lantern]
                            + "     "
                            + (ink == 0
                                    ? "빈 줄"
                                    : Clues.ink(ink));
            case 9 ->
                    "A "
                            + (s[0] + 1)
                            + "    B "
                            + (s[1] + 1)
                            + "    C "
                            + (s[2] + 1)
                            + "    D "
                            + (s[3] + 1)
                            + "    E "
                            + (s[4] + 1)
                            + "\n\n가로   "
                            + bits(l.masks[0], 5)
                            + "\n사선   "
                            + bits(l.masks[1], 9)
                            + "\n각인   "
                            + bits(LightLab.DIAGONAL_SEALS, 9);
            case 10 -> {
                StringJoiner line = new StringJoiner("  ");
                for (int i = 0; i < 7; i++) line.add((i + 1) + (s[i] == 0 ? "／" : "＼"));
                for (int i = 0; i < 3; i++)
                    line.add("\n" + MARK[1 << i] + "   " + trace(l.traces.get(i)));
                if (back >= 0)
                    line.add("\n역추적   " + MARK[1 << back] + "    " + trace(l.reverse(back)));
                yield line.toString();
            }
            case 11 -> {
                StringJoiner list = new StringJoiner("\n");
                for (int i = 0; i < 3; i++)
                    list.add(MARK[1 << i] + " 차양    " + bits(l.masks[i], 9));
                list.add("물 위에 새긴 글 / 비친 글");
                for (int y = 0; y < 3; y++) {
                    StringJoiner line = new StringJoiner("     ");
                    for (int x = 0; x < 3; x++) {
                        int i = y * 3 + x;
                        line.add(
                                l.goal[i] < 0
                                        ? " - "
                                        : MARK[l.goal[i]]
                                                + "/"
                                                + MARK[l.received[LightLab.reflect(i)]]);
                    }
                    list.add(line.toString());
                }
                yield list.toString();
            }
            default -> throw new IllegalStateException();
        };
    }
}
