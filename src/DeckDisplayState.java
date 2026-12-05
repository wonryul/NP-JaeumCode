import java.util.Arrays;

// 서버가 보낸 순서대로 카드 뒷면을 표시한다. 조커 배치 중의 UNKNOWN은 화면에서만 사용한다.
public class DeckDisplayState {
    String[] slots = new String[0];
    int selectedSlot; // 더미 슬롯은 1부터, 선택 전에는 0
    int remaining = -1;
    private long gameId = -1;

    void update(long id, int total, int black, int white, String slotList) {
        if (id < gameId || total < 0 || total > 30) return;
        String[] next;
        if (black == -1 && white == -1 && slotList == null) {
            next = new String[total];
            Arrays.fill(next, "UNKNOWN");
        } else {
            if (slotList == null) return;
            next = slotList.split(",", -1);
            if (next.length > 30) return;
            int blackSlots = 0;
            int whiteSlots = 0;
            for (String color : next) {
                switch (color) {
                case "BLACK": blackSlots++; break;
                case "WHITE": whiteSlots++; break;
                case "EMPTY": break;
                default: return;
                }
            }
            if (blackSlots != black || whiteSlots != white || blackSlots + whiteSlots != total) return;
        }
        slots = next;
        remaining = total;
        if (id != gameId || !isAvailable(selectedSlot)) selectedSlot = 0;
        gameId = id;
    }

    boolean isAvailable(int slot) {
        return slot >= 1 && slot <= slots.length
                && ("BLACK".equals(slots[slot - 1]) || "WHITE".equals(slots[slot - 1]));
    }

    void reset() {
        slots = new String[0];
        selectedSlot = 0;
        remaining = -1;
        gameId = -1;
    }
}
