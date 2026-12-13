import java.util.List;
import java.util.StringJoiner;

final class GameMessages {
    private GameMessages() {}

    // 기존 첫 환영 메시지를 로그인 성공 응답으로 사용한다.
    static final String LOGIN_OK = "Welcome to Java chat server\n";
    static final String LOGIN_DUPLICATE_NAME = "/ERROR LOGIN DUPLICATE_NAME\n";
    static final String LOGIN_BAD_FORMAT = "/ERROR LOGIN BAD_FORMAT\n";

    static String deckState(String roomId, long gameId, int total, int black, int white,
                            List<String> slotColors) {
        StringJoiner slots = new StringJoiner(",");
        for (String color : slotColors) {
            slots.add(color == null ? "EMPTY" : color);
        }
        return "/DECK_COUNT " + roomId + " " + total + "\n"
                + "/DECK_STATE " + roomId + " " + gameId + " " + total
                + " " + black + " " + white + (slots.length() == 0 ? "" : " " + slots) + "\n";
    }

    static String card(String roomId, String ownerId, Card card, boolean ownCard, String place, int slot) {
        boolean opened = card.isOpened();
        String consonant = ownCard || opened ? card.getConsonant() : "?";
        return "/CARD " + roomId + " " + ownerId + " " + card.getCardId() + " " + card.getColor()
                + " " + consonant + " " + (opened ? 1 : 0) + " " + place + " " + slot + "\n";
    }

    static String hintState(String roomId, int hintCount, boolean hintUsedThisTurn) {
        return "/HINT_STATE " + roomId + " " + hintCount + " " + (hintUsedThisTurn ? 1 : 0) + "\n";
    }

    static String hintResult(String roomId, String hint) {
        return "/HINT_RESULT " + roomId + " " + hint + "\n";
    }

    static String turn(String roomId, String playerId, String phase) {
        return "/TURN " + roomId + " " + playerId + " " + phase + "\n";
    }

    static String turnTime(String roomId, String playerId, long remainingSeconds) {
        return "/TURN_TIME " + roomId + " " + (playerId.isEmpty() ? "NONE" : playerId)
                + " " + remainingSeconds + "\n";
    }
}
