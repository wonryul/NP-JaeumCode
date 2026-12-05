import java.util.Collections;
import java.util.Random;
import java.util.Vector;

// 화면에 남겨 둘 카드 뒷면의 색만 보관한다. 실제 카드나 덱 순서는 담지 않는다.
public class DeckDisplayState {
    final Vector<String> slots = new Vector<>();
    private Random random = new Random();
    private long visualSeed = Long.MIN_VALUE;
    private int total = -1;
    private int black = -1;
    private int white = -1;

    public void update(long seed, int count, int blackCount, int whiteCount) {
        if (count < 0) {
            slots.clear();
            visualSeed = Long.MIN_VALUE;
            total = -1; black = -1; white = -1;
            return;
        }
        boolean known = blackCount >= 0 && whiteCount >= 0;
        if (known && blackCount + whiteCount != count) return;
        if (!known && (blackCount != -1 || whiteCount != -1)) return;
        if (seed != visualSeed || total < 0 || count > total || (black < 0 && known)
                || (black >= 0 && !known)
                || (known && (blackCount > black || whiteCount > white))) {
            initialize(seed, count, blackCount, whiteCount);
            return;
        }
        if (count == total && blackCount == black && whiteCount == white) return;
        if (known) {
            remove("BLACK", black - blackCount);
            remove("WHITE", white - whiteCount);
        } else remove("UNKNOWN", total - count);
        total = count; black = blackCount; white = whiteCount;
    }

    private void initialize(long seed, int count, int blackCount, int whiteCount) {
        visualSeed = seed;
        random = new Random(seed);
        slots.clear();
        if (blackCount >= 0 && whiteCount >= 0) {
            for (int i = 0; i < blackCount; i++) slots.add("BLACK");
            for (int i = 0; i < whiteCount; i++) slots.add("WHITE");
        } else {
            for (int i = 0; i < count; i++) slots.add("UNKNOWN");
        }
        Collections.shuffle(slots, random);
        total = count; black = blackCount; white = whiteCount;
    }

    private void remove(String color, int count) {
        Vector<Integer> candidates = new Vector<>();
        for (int i = 0; i < slots.size(); i++) {
            if (color.equals(slots.get(i))) candidates.add(i);
        }
        for (int i = 0; i < count && !candidates.isEmpty(); i++) {
            int selected = random.nextInt(candidates.size());
            int slot = candidates.remove(selected);
            slots.set(slot, null); // 칸을 지우지 않아 남은 카드의 위치가 밀리지 않는다.
        }
    }

    public int remaining() { return total; }
}
