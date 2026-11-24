
public class Card {

	private final String cardId;
	private final String consonant;
	private final String color;
	private boolean opened;
	
	
	public Card(String cardId, String consonant, String color) {
		
		this.cardId = cardId;
		this.consonant = consonant;
		this.color = color;
		opened = false;
	}
	
	public String getCardId() {
	    return cardId;
	}
	
	public String getConsonant() {
	    return consonant;
	}
	
	public String getColor() {
	    return color;
	}
	
	public boolean isOpened() {
	    return opened;
	}
	
	public void open() {
		opened = true;
	}
}
