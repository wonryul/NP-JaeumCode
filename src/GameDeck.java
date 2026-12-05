import java.util.ArrayList;
import java.util.List;

// 초기 배분 뒤의 더미. 서버는 기존 방 잠금 안에서 조회하고 뽑는다.
final class GameDeck {
    private final List<Card> remainingCards;
    private final Card[] slots;

    GameDeck() {
        this(List.of());
    }

    GameDeck(List<Card> cards) {
        remainingCards = new ArrayList<>(cards);
        slots = remainingCards.toArray(new Card[0]);
    }

    int remainingCount() {
        return remainingCards.size();
    }

    boolean isEmpty() {
        return remainingCards.isEmpty();
    }

    int slotCount() {
        return slots.length;
    }

    boolean isValidSlot(int slot) {
        return slot >= 1 && slot <= slots.length;
    }

    private Card cardAt(int slot) {
        return isValidSlot(slot) ? slots[slot - 1] : null;
    }

    String slotColor(int slot) {
        Card card = cardAt(slot);
        return card == null ? null : card.getColor();
    }

    Card draw(int slot) {
        Card card = cardAt(slot);
        if (card == null) return null;
        remainingCards.remove(card);
        slots[slot - 1] = null;
        return card;
    }
}
