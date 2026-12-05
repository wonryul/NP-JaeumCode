import java.util.Collections;
import java.util.Comparator;
import java.util.Vector;

public final class CardRules {
    static final String CONSONANT_ORDER = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ";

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

    public static void dealInitialCards(Vector<Card> deck, Vector<Card> player1Hand,
                                        Vector<Card> player2Hand, int count) {
        for (int i = 0; i < count; i++) {
            player1Hand.add(takeCard(deck));
            player2Hand.add(takeCard(deck));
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
}
