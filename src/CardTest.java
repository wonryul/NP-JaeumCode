import java.util.*;

public class CardTest {
	static final String CONSONANT_ORDER = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ";
	
	// 초기 손 패 정렬
	public static void prepareInitialHand(Vector<Card> dealtCards, Vector<Card> normalCards, Vector<Card> unplacedJokers) {

	    for (int i = 0; i < dealtCards.size(); i++) {
		    Card card = dealtCards.get(i);

		    if (card.getConsonant().equals("JOKER")) {
		    	unplacedJokers.add(card);
		    } else {
		        normalCards.add(card);
		    }
		}
	    sortHand(normalCards);
	}
	
	// 초기 카드 배분
	public static void dealInitialCards(Vector<Card> deck, Vector<Card> player1Hand, Vector<Card> player2Hand, int count) {
		for (int i = 0; i < count; i++) {
			Card cardP1 = takeCard(deck);
			player1Hand.add(cardP1);
			Card cardP2 = takeCard(deck);
			player2Hand.add(cardP2);
		}
	}
	
	// 카드 가져가기
	public static Card takeCard(Vector<Card> deck) {
		if (deck.isEmpty()) {
			return null;
		}
	    // 마지막 카드를 제거해서 반환
		return deck.remove(deck.size() - 1);
	}
	
	// 손 패 정렬
	public static void sortHand(Vector<Card> hand) {		
		Collections.sort(hand, (a, b) -> Integer.compare(getSortKey(a), getSortKey(b)));
	}
	
	// 덱 생성
	public static Vector<Card> createDeck() {
		Vector<Card> deck = new Vector<>();

		String[] consonants = { "ㄱ", "ㄴ", "ㄷ", "ㄹ", "ㅁ", "ㅂ", "ㅅ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ" };
		String[] colors = { "BLACK", "WHITE" };
		
		Vector<String> cardIds = new Vector<>();
		
		for(int i = 1; i < 31; i++) {
			
			cardIds.add("C" + i);
		}
		Collections.shuffle(cardIds);
		
		for (int i = 0; i < consonants.length * colors.length; i++) {
		    int consonantIndex = i / colors.length;
		    int colorIndex = i % colors.length;
		    
		    Card card = new Card(cardIds.get(i), consonants[consonantIndex], colors[colorIndex]);
		    deck.add(card);
		}
		
		Card blackJoker = new Card(cardIds.get(28), "JOKER", "BLACK");
		Card whiteJoker = new Card(cardIds.get(29), "JOKER", "WHITE");
		
	    deck.add(blackJoker);
	    deck.add(whiteJoker);
		
	    Collections.shuffle(deck);
		
	    return deck;
	}

	// 손 패 정렬 키
	public static int getSortKey(Card card) {
	    int consonantIndex = CONSONANT_ORDER.indexOf(card.getConsonant());

	    // BLACK이면 0, WHITE면 1
	    int colorIndex;
	    if (card.getColor().equals("BLACK")) {
	    	colorIndex = 0;
	    }
	    else {
	    	colorIndex = 1;
	    }
	    
	    // 자음 순번 * 2 + 색상 순번 반환
	    return consonantIndex * 2 + colorIndex;
	}
	
	public static void main(String[] args) {
		// TODO Auto-generated method stub
		
		// 손 패 정렬 시 일반 카드 조커 카드 분리
		Vector<Card> player1NormalCards = new Vector<>();
		Vector<Card> player1UnplacedJokers = new Vector<>();

		Vector<Card> player2NormalCards = new Vector<>();
		Vector<Card> player2UnplacedJokers = new Vector<>();
		
		Vector<Card> player1Hand = new Vector<>();
		Vector<Card> player2Hand = new Vector<>();
		
		
		// 덱 생성
		Vector<Card> deck = createDeck();
		
		for (int i = 0; i < deck.size(); i++) {
		//	System.out.println(deck.get(i).getCardId() + " " + deck.get(i).getColor() + " " + deck.get(i).getConsonant());
		}

		// 인당 손 패 개수
		int count = 6;
		dealInitialCards(deck, player1Hand, player2Hand, count);
		
		prepareInitialHand(player1Hand, player1NormalCards, player1UnplacedJokers);
		prepareInitialHand(player2Hand, player2NormalCards, player2UnplacedJokers);
		
		System.out.println(player1NormalCards.size() + player1UnplacedJokers.size());
		System.out.println(player2NormalCards.size() + player2UnplacedJokers.size());
		System.out.println(deck.size());
		
	}
}
