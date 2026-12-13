import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Vector;
import java.util.concurrent.ThreadLocalRandom;

public final class CardRules {
    static final String CONSONANT_ORDER = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ";
    private static final int HINT_RANGE_SIZE = 5;
    private static final String TENSE_CONSONANTS = "ㄱㄷㅂㅅㅈ";

    private CardRules() {}

    public static Vector<Card> createDeck() {
        Vector<Card> deck = new Vector<>();
        String[] colors = { "BLACK", "WHITE" };
        int cardCount = (CONSONANT_ORDER.length() + 1) * colors.length;
        Vector<String> cardIds = new Vector<>();
        for (int i = 1; i <= cardCount; i++) {
            cardIds.add("C" + i);
        }
        Collections.shuffle(cardIds);

        for (int i = 0; i < CONSONANT_ORDER.length(); i++) {
            String consonant = String.valueOf(CONSONANT_ORDER.charAt(i));
            for (String color : colors) {
                deck.add(new Card(cardIds.get(deck.size()), consonant, color));
            }
        }
        for (String color : colors) {
            deck.add(new Card(cardIds.get(deck.size()), "JOKER", color));
        }
        Collections.shuffle(deck);
        return deck;
    }

    public static int getInitialCardCount(int playerCount) {
        if (playerCount == 2) return 6;
        if (playerCount == 3) return 5;
        if (playerCount == 4) return 4;
        throw new IllegalArgumentException("참가 인원은 2~4명이어야 합니다.");
    }

    public static void dealInitialCards(Vector<Card> deck, List<Vector<Card>> playerHands, int count) {
        for (int i = 0; i < count; i++) {
            for (Vector<Card> hand : playerHands) {
                hand.add(takeCard(deck));
            }
        }
    }

    // 초기 배분은 덱의 마지막 카드부터 가져온다.
    private static Card takeCard(Vector<Card> deck) {
        if (deck.isEmpty()) return null;
        return deck.remove(deck.size() - 1);
    }

    public static void prepareInitialHand(Vector<Card> dealtCards, Vector<Card> normalCards,
                                          Vector<Card> unplacedJokers) {
        for (Card card : dealtCards) {
            if (card.getConsonant().equals("JOKER")) {
                unplacedJokers.add(card);
            } else {
                normalCards.add(card);
            }
        }
        sortHand(normalCards);
    }

    private static void sortHand(Vector<Card> hand) {
        hand.sort(Comparator.comparingInt(CardRules::getSortKey));
    }

    public static int getSortKey(Card card) {
        int consonantIndex = CONSONANT_ORDER.indexOf(card.getConsonant());
        int colorIndex = card.getColor().equals("BLACK") ? 0 : 1;
        return consonantIndex * 2 + colorIndex;
    }

    static String createHint(List<Card> hand, int slot) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String consonant = hand.get(slot).getConsonant();
        if ("JOKER".equals(consonant)) {
            String left = nearestConsonant(hand, slot, -1);
            String right = nearestConsonant(hand, slot, 1);
            if (left == null && right == null) return null;
            if (left == null) consonant = right;
            else if (right == null) consonant = left;
            else consonant = random.nextBoolean() ? left : right;
        } else if (random.nextBoolean()) {
            return TENSE_CONSONANTS.contains(consonant) ? "된소리 형태가 있습니다." : "된소리 형태가 없습니다.";
        }

        // 기준 자음을 포함하면서 다섯 글자가 모두 들어가는 시작점 중 하나를 고른다.
        int index = CONSONANT_ORDER.indexOf(consonant);
        int first = Math.max(0, index - HINT_RANGE_SIZE + 1);
        int last = Math.min(index, CONSONANT_ORDER.length() - HINT_RANGE_SIZE);
        int start = random.nextInt(first, last + 1);
        String range = CONSONANT_ORDER.substring(start, start + HINT_RANGE_SIZE);
        return "참고 범위: " + String.join(" ", range.split(""));
    }

    private static String nearestConsonant(List<Card> hand, int slot, int step) {
        for (int i = slot + step; i >= 0 && i < hand.size(); i += step) {
            String consonant = hand.get(i).getConsonant();
            if (!"JOKER".equals(consonant)) return consonant;
        }
        return null;
    }
}
