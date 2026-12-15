import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import java.util.Vector;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

final class GameService {
    private static final int MAX_HINTS = 2;
    private static final int INITIAL_JOKER_PLACEMENT_SECONDS = 10;
    private static final long TURN_LIMIT_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final long CORRECT_GUESS_EXTENSION_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final String PLACING_JOKERS = "PLACING_JOKERS";
    private static final String GUESS_NO_DRAW = "GUESS_NO_DRAW";
    private static final String CHOOSE_PENALTY = "CHOOSE_PENALTY";
    private static final String TURN_FINISHED = "TURN_FINISHED";
    static final String GAME_FINISHED = "FINISHED";

    private final JavaChatServer server;
    // 서버의 방 목록과 같은 모니터. 두 잠금이 필요하면 방을 먼저 잠근다.
    private final Object roomsLock;
    private final ScheduledExecutorService jokerPlacementScheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "initial-joker-placement");
        thread.setDaemon(true);
        return thread;
    });
    private final ScheduledExecutorService turnScheduler = createTurnScheduler();

    private static ScheduledExecutorService createTurnScheduler() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2, task -> {
            Thread thread = new Thread(task, "turn-timeout");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    GameService(JavaChatServer server, Object roomsLock) {
        this.server = server;
        this.roomsLock = roomsLock;
    }

    // 전원 준비 확인과 상태 변경을 묶어 같은 방이 두 번 시작하지 않게 한다.
    void StartGame(JavaChatServer.GameRoom room, JavaChatServer.UserService requester) {
        if (room == null) return;
        synchronized (room) {
            Vector<JavaChatServer.GamePlayer> players;
            int initialCardCount;
            long gameId;
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
                if (!room.gameState.equals("WAITING")) return;
                List<JavaChatServer.UserService> members = room.memberSnapshot();
                if (members.size() < JavaChatServer.MIN_PLAYERS
                        || members.size() > JavaChatServer.ROOM_CAPACITY) return;
                for (JavaChatServer.UserService user : members) {
                    if (!user.isReadyForGame()) return;
                }
                room.gamePlayers.clear();
                for (int i = 0; i < members.size(); i++) {
                    room.gamePlayers.add(server.new GamePlayer("P" + (i + 1), members.get(i)));
                }
                initialCardCount = CardRules.getInitialCardCount(members.size());
                Vector<Vector<Card>> playerHands = new Vector<>();
                for (JavaChatServer.GamePlayer player : room.gamePlayers) {
                    playerHands.add(player.hand);
                }
                Vector<Card> deck = CardRules.createDeck();
                CardRules.dealInitialCards(deck, playerHands, initialCardCount);
                room.setRemainingDeck(deck);
                for (int i = 0; i < room.gamePlayers.size(); i++) {
                    JavaChatServer.GamePlayer player = room.gamePlayers.get(i);
                    Vector<Card> normalCards = new Vector<>();
                    CardRules.prepareInitialHand(player.hand, normalCards, player.unplacedJokers);
                    player.hand = normalCards;
                }
                gameId = ++room.gameId;
                room.turnPhase = PLACING_JOKERS;
                room.gameState = "PLAYING";
                players = new Vector<>(room.gamePlayers);
            }
            // 전송 중 접속이 끊기면 logout()이 같은 방 잠금 안에서 판을 초기화할 수 있다.
            server.WriteRoomState(room);
            if (room.gameId != gameId) return;
            server.WriteRoom(room, "[" + room.id()
                    + "] 모든 참가자가 준비되어 카드를 배분했습니다.\n");
            if (room.gameId != gameId) return;
            for (int i = 0; i < players.size(); i++) {
                JavaChatServer.GamePlayer player = players.get(i);
                player.user.WriteOne("/GAME_START " + room.id() + " " + player.playerId
                        + " " + players.size() + " " + initialCardCount + "\n");
                if (room.gameId != gameId) return;
                player.user.WriteOne("[" + room.id() + "] 이번 판의 참가자 ID는 "
                        + player.playerId + "입니다.\n");
                if (room.gameId != gameId) return;
            }
            for (int i = 0; i < players.size(); i++) {
                JavaChatServer.GamePlayer player = players.get(i);
                server.WriteRoom(room, "/PLAYER " + room.id() + " " + player.playerId
                        + " " + player.user.userName() + "\n");
                if (room.gameId != gameId) return;
                WriteHand(room, player, player);
                if (room.gameId != gameId) return;
                for (int j = 0; j < player.unplacedJokers.size(); j++) {
                    WriteOwnCard(room, player, player.unplacedJokers.get(j), "UNPLACED", 0);
                    if (room.gameId != gameId) return;
                }
                player.user.WriteOne("[" + room.id() + "] 초기 카드 " + initialCardCount
                        + "장: 일반 " + player.hand.size() + "장, 배치 전 조커 "
                        + player.unplacedJokers.size() + "장.\n");
                if (room.gameId != gameId) return;
            }
            WriteDeckState(room);
            if (room.gameId != gameId) return;
            room.jokerPlacementDeadlineNanos = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(INITIAL_JOKER_PLACEMENT_SECONDS);
            room.jokerPlacementTask = jokerPlacementScheduler.schedule(
                    () -> FinishInitialJokerPlacement(room, gameId),
                    INITIAL_JOKER_PLACEMENT_SECONDS, TimeUnit.SECONDS);
            server.WriteRoom(room, "/JOKER_PLACEMENT " + room.id() + " " + INITIAL_JOKER_PLACEMENT_SECONDS + "\n");
            if (room.gameId != gameId) return;
            server.WriteRoom(room, "[" + room.id() + "] " + INITIAL_JOKER_PLACEMENT_SECONDS
                    + "초 동안 초기 카드 배치를 진행합니다. 조커가 있으면 원하는 위치를 선택해 주세요.\n");
            if (room.gameId != gameId) return;
            server.AppendText("[" + room.id() + "] /PLACE_JOKER 카드ID 슬롯으로 초기 조커 배치. 슬롯은 0부터 시작합니다.");
            server.AppendText("[" + room.id() + "] 방 상태: WAITING -> PLAYING (초기 배분 완료)");
        }
    }

    private void FinishInitialJokerPlacement(JavaChatServer.GameRoom room, long gameId) {
        synchronized (room) {
            Vector<JavaChatServer.GamePlayer> players;
            synchronized (roomsLock) {
                if (room.gameId != gameId || !server.hasRoom(room)
                        || !"PLAYING".equals(room.gameState) || !PLACING_JOKERS.equals(room.turnPhase)) return;
                for (JavaChatServer.GamePlayer player : room.gamePlayers) {
                    if (player.user.isLoggedOut()) return;
                }
                players = new Vector<>(room.gamePlayers);
                room.jokerPlacementTask = null;
            }

            for (JavaChatServer.GamePlayer player : players) {
                if (player.unplacedJokers.isEmpty()) continue;
                while (!player.unplacedJokers.isEmpty()) {
                    String cardId = player.unplacedJokers.firstElement().getCardId();
                    int slot = ThreadLocalRandom.current().nextInt(player.hand.size() + 1);
                    player.placeInitialJoker(cardId, slot);
                }
                WriteHand(room, player, player);
                if (room.gameId != gameId) return;
            }

            for (JavaChatServer.GamePlayer owner : players) {
                for (JavaChatServer.GamePlayer recipient : players) {
                    if (recipient != owner) WriteHand(room, owner, recipient);
                    if (room.gameId != gameId) return;
                }
            }
            OnInitialPlacementComplete(room);
        }
    }

    // 초기 손패 전송 직후 첫 차례를 시작한다.
    private void OnInitialPlacementComplete(JavaChatServer.GameRoom room) {
        int firstIndex = ThreadLocalRandom.current().nextInt(room.gamePlayers.size());
        JavaChatServer.GamePlayer firstPlayer = room.gamePlayers.get(firstIndex);
        BeginTurn(room, firstPlayer);
        long gameId = room.gameId;
        WriteDeckState(room);
        if (room.gameId != gameId) return;
        server.WriteRoom(room, TurnMessage(room));
        if (room.gameId != gameId) return;
        WriteTurnTime(room);
        if (room.gameId != gameId) return;
        String message = "[" + room.id() + "] 첫 차례는 " + firstPlayer.user.userName()
                + "님(" + firstPlayer.playerId + ")입니다. ";
        if (GUESS_NO_DRAW.equals(room.turnPhase)) {
            message += "남은 카드가 없어 바로 추리할 수 있습니다.\n";
            server.AppendText("[" + room.id() + "] /GUESS 카드ID 자음으로 추리합니다.");
        } else {
            message += "카드를 뽑아 주세요.\n";
            server.AppendText("[" + room.id() + "] /DRAW 더미슬롯번호로 카드 한 장 가져오기. 번호는 1부터 시작합니다.");
        }
        server.WriteRoom(room, message);
    }

    private void WriteDeckState(JavaChatServer.GameRoom room) {
        int black = 0;
        int white = 0;
        int total;
        long gameId;
        List<String> slotColors = new ArrayList<>();
        synchronized (roomsLock) {
            total = room.deck().remainingCount();
            gameId = room.gameId;
            if (room.turnPhase.equals(PLACING_JOKERS)) {
                black = -1;
                white = -1;
            } else {
                for (int slot = 1; slot <= room.deck().slotCount(); slot++) {
                    String color = room.deck().slotColor(slot);
                    slotColors.add(color);
                    if ("BLACK".equals(color)) black++;
                    else if (color != null) white++;
                }
            }
        }
        // 초기 조커 배치 중에는 슬롯 색상 목록 자체를 보내지 않는다.
        server.WriteRoom(room, GameMessages.deckState(room.id(), gameId, total, black, white, slotColors));
    }

    private String TurnMessage(JavaChatServer.GameRoom room) {
        return GameMessages.turn(room.id(), room.turnPlayerId, room.turnPhase);
    }

    // 차례 시작과 시간 변경 때 전송한다. 초 단위 표시는 클라이언트에서 줄여 나간다.
    void WriteTurnTime(JavaChatServer.GameRoom room) {
        long remainingSeconds = 0;
        if ("PLAYING".equals(room.gameState) && !TURN_FINISHED.equals(room.turnPhase)
                && room.turnTimeoutTask != null) {
            long remainingNanos = room.turnDeadlineNanos - System.nanoTime();
            if (remainingNanos > 0) {
                long oneSecond = TimeUnit.SECONDS.toNanos(1);
                remainingSeconds = (remainingNanos + oneSecond - 1) / oneSecond;
            }
        }
        server.WriteRoom(room, GameMessages.turnTime(room.id(), room.turnPlayerId, remainingSeconds));
    }

    private void WriteHand(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer owner,
            JavaChatServer.GamePlayer recipient) {
        long gameId = room.gameId;
        for (int i = 0; i < owner.hand.size(); i++) {
            WriteCard(room, owner, recipient, owner.hand.get(i), "HAND", i + 1);
            if (room.gameId != gameId) return;
        }
    }

    private void WriteOwnCard(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player,
            Card card, String place, int slot) {
        WriteCard(room, player, player, card, place, slot);
    }

    private void WriteCard(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer owner,
            JavaChatServer.GamePlayer recipient, Card card, String place, int slot) {
        recipient.user.WriteOne(GameMessages.card(room.id(), owner.playerId, card, recipient == owner, place, slot));
    }

    void RequestPlaceJoker(JavaChatServer.UserService requester, String cardId, int slot) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();

        if (room == null) {
            requester.WriteOne("/ERROR PLACE_JOKER NOT_IN_ROOM\n");
            return;
        }

        synchronized (room) {
            String errorCode = null;
            JavaChatServer.GamePlayer player;

            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) {
                    return;
                }

                player = room.findPlayer(requester);

                if (GAME_FINISHED.equals(room.gameState)) {
                    errorCode = "GAME_FINISHED";
                } else if (player == null) {
                    errorCode = "NOT_A_PLAYER";
                } else if (player.eliminated) {
                    errorCode = "PLAYER_ELIMINATED";
                } else if (!PLACING_JOKERS.equals(room.turnPhase)) {
                    errorCode = "NOT_PLACING_JOKERS";
                } else if (System.nanoTime() - room.jokerPlacementDeadlineNanos >= 0) {
                    errorCode = "PLACEMENT_EXPIRED";
                } else if (!player.placeInitialJoker(cardId, slot)) {
                    errorCode = "INVALID_PLACEMENT";
                }
            }

            if (errorCode != null) {
                requester.WriteOne("/ERROR PLACE_JOKER " + errorCode + "\n");
                return;
            }

            // 조커를 삽입하면 뒤쪽 카드의 위치도 바뀌므로 손패를 다시 보낸다.
            long gameId = room.gameId;
            WriteHand(room, player, player);
            if (room.gameId != gameId) return;
            requester.WriteOne("조커를 배치했습니다.\n");
        }
    }

    void RequestDraw(JavaChatServer.UserService requester, int deckSlot) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR DRAW NOT_IN_ROOM\n");
            requester.WriteOne("[로비] 방에 입장한 뒤 요청해 주세요.\n");
            return;
        }
        synchronized (room) {
            String errorCode;
            JavaChatServer.GamePlayer player;
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
                player = room.findPlayer(requester);
                errorCode = GetTurnActionError(room, player);
                if (errorCode == null) {
                    if (GUESS_NO_DRAW.equals(room.turnPhase)) {
                        errorCode = "DECK_EMPTY";
                    } else if (CHOOSE_PENALTY.equals(room.turnPhase)) {
                        errorCode = "PENALTY_REQUIRED";
                    } else if (!room.turnPhase.equals("WAIT_DRAW")) {
                        errorCode = "ALREADY_DRAWN";
                    } else if (!room.deck().isValidSlot(deckSlot)) {
                        errorCode = "INVALID_SLOT";
                    } else {
                        Card card = room.deck().draw(deckSlot);
                        if (card == null) {
                            errorCode = "EMPTY_SLOT";
                        } else {
                            player.drawnCard = card;
                            player.selectedDrawnSlot = -1;
                            room.guessedCorrectlyThisTurn = false;
                            room.turnPhase = "DRAW_DONE";
                        }
                    }
                }
            }
            if (errorCode != null) {
                requester.WriteOne("/ERROR DRAW " + errorCode + "\n");
                requester.WriteOne("[" + room.id() + "] " + DrawErrorMessage(errorCode) + "\n");
                return;
            }
            long gameId = room.gameId;
            WriteCardToPlayers(room, player, player.drawnCard, "DRAWN", 0);
            if (room.gameId != gameId) return;
            WriteDrawnCardSlots(room, player);
            if (room.gameId != gameId) return;
            server.AppendText("[" + room.id()
                    + "] /GUESS 카드ID 자음으로 추리하고 /PLACE_DRAWN 슬롯으로 턴 종료 시 넣을 위치를 선택할 수 있습니다.\n");
            if (room.gameId != gameId) return;
            WriteDeckState(room);
            if (room.gameId != gameId) return;
            server.WriteRoom(room, TurnMessage(room));
            if (room.gameId != gameId) return;
            server.AppendText("[" + room.id() + "] " + requester.userName() + "의 카드 한 장 가져오기 완료");
        }
    }

    private String DrawErrorMessage(String errorCode) {
        switch (errorCode) {
        case "GAME_FINISHED": return "이미 종료된 판입니다.";
        case "GAME_NOT_STARTED": return "2명 이상 참가하고 전원 준비한 뒤 요청해 주세요.";
        case "NOT_A_PLAYER": return "이번 판의 참가자가 아닙니다.";
        case "PLAYER_ELIMINATED": return "이번 판에서 탈락했습니다.";
        case PLACING_JOKERS: return "초기 조커 배치가 끝난 뒤 카드를 가져올 수 있습니다.";
        case "NOT_YOUR_TURN": return "본인의 차례에만 요청할 수 있습니다.";
        case TURN_FINISHED: return "이미 종료한 차례입니다.";
        case "TURN_EXPIRED": return "차례의 제한 시간이 끝났습니다.";
        case "DECK_EMPTY": return "남은 카드가 없어 바로 추리할 수 있습니다.";
        case "PENALTY_REQUIRED": return "공개할 자기 카드를 먼저 선택해 주세요.";
        case "ALREADY_DRAWN": return "이번 차례에 이미 카드를 가져왔습니다.";
        case "INVALID_SLOT": return "더미 슬롯 번호가 범위를 벗어났습니다.";
        case "EMPTY_SLOT": return "이미 카드를 뽑은 더미 슬롯입니다.";
        default: throw new IllegalArgumentException(errorCode);
        }
    }

    private void WriteDrawnCardSlots(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player) {
        if (player.drawnCard == null) return;

        StringJoiner slots = new StringJoiner(" ");
        for (int slot : player.validDrawnCardSlots()) slots.add(Integer.toString(slot));
        player.user.WriteOne("/DRAWN_SLOTS " + room.id() + " " + player.drawnCard.getCardId() + " " + slots + "\n");
    }

    // 방 잠금 상태에서 현재 턴의 행동 요청에 공통으로 적용한다.
    private String GetTurnActionError(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player) {
        if (GAME_FINISHED.equals(room.gameState)) return "GAME_FINISHED";
        if (!"PLAYING".equals(room.gameState)) return "GAME_NOT_STARTED";
        if (player == null) return "NOT_A_PLAYER";
        if (player.eliminated) return "PLAYER_ELIMINATED";
        if (PLACING_JOKERS.equals(room.turnPhase)) return "PLACING_JOKERS";
        if (!player.playerId.equals(room.turnPlayerId)) return "NOT_YOUR_TURN";
        if (TURN_FINISHED.equals(room.turnPhase)) return TURN_FINISHED;
        if (IsTurnExpired(room, System.nanoTime())) return "TURN_EXPIRED";
        return null;
    }

    private String GetGuessActionError(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player) {
        String error = GetTurnActionError(room, player);
        if (error != null) return error;
        if (GUESS_NO_DRAW.equals(room.turnPhase) || "DRAW_DONE".equals(room.turnPhase)) return null;
        return CHOOSE_PENALTY.equals(room.turnPhase) ? "PENALTY_REQUIRED" : "DRAW_REQUIRED";
    }

    private static final class GuessTarget {
        final JavaChatServer.GamePlayer owner;
        final int slot;
        final Card card;

        GuessTarget(JavaChatServer.GamePlayer owner, int slot) {
            this.owner = owner;
            this.slot = slot;
            this.card = owner.hand.get(slot);
        }
    }

    // 방 잠금 안에서 추리와 힌트의 대상을 찾고, 실패하면 요청자에게만 오류를 보낸다.
    private GuessTarget FindGuessTarget(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player,
            String cardId, String action) {
        for (JavaChatServer.GamePlayer opponent : room.gamePlayers) {
            if (opponent == player || opponent.eliminated) continue;
            int slot = opponent.findHandSlot(cardId);
            if (slot < 0) continue;

            GuessTarget target = new GuessTarget(opponent, slot);
            if (!target.card.isOpened()) return target;
            player.user.WriteOne("/ERROR " + action + " ALREADY_OPEN\n");
            return null;
        }
        player.user.WriteOne("/ERROR " + action + " INVALID_TARGET\n");
        return null;
    }

    void RequestHint(JavaChatServer.UserService requester, String cardId) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR HINT NOT_IN_ROOM\n");
            return;
        }
        synchronized (room) {
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
            }
            JavaChatServer.GamePlayer player = room.findPlayer(requester);
            String error = GetGuessActionError(room, player);
            if (error != null) {
                requester.WriteOne("/ERROR HINT " + error + "\n");
                return;
            }

            GuessTarget target = FindGuessTarget(room, player, cardId, "HINT");
            if (target == null) return;
            if (player.hintUsedThisTurn) {
                requester.WriteOne("/ERROR HINT HINT_ALREADY_USED\n");
                return;
            }
            if (player.hintCount == 0) {
                requester.WriteOne("/ERROR HINT NO_HINTS\n");
                return;
            }

            String hint = CardRules.createHint(target.owner.hand, target.slot);
            if (hint == null) {
                requester.WriteOne("/ERROR HINT NO_REFERENCE\n");
                return;
            }
            if (IsTurnExpired(room, System.nanoTime())) {
                requester.WriteOne("/ERROR HINT TURN_EXPIRED\n");
                return;
            }
            player.hintCount--;
            player.hintUsedThisTurn = true;
            requester.WriteOne(GameMessages.hintState(room.id(), player.hintCount, player.hintUsedThisTurn)
                    + GameMessages.hintResult(room.id(), hint));
            server.AppendText("[" + room.id() + "] " + requester.userName() + " 힌트: " + hint);
        }
    }

    void RequestGuess(JavaChatServer.UserService requester, String cardId, String guessedConsonant) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR GUESS NOT_IN_ROOM\n");
            return;
        }
        synchronized (room) {
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
            }
            JavaChatServer.GamePlayer player = room.findPlayer(requester);
            String error = GetGuessActionError(room, player);
            boolean noDrawTurn = GUESS_NO_DRAW.equals(room.turnPhase);
            if (error == null && !"JOKER".equals(guessedConsonant)
                    && (guessedConsonant.length() != 1 || !CardRules.CONSONANT_ORDER.contains(guessedConsonant))) {
                error = "INVALID_CONSONANT";
            }
            if (error != null) {
                requester.WriteOne("/ERROR GUESS " + error + "\n");
                return;
            }

            GuessTarget target = FindGuessTarget(room, player, cardId, "GUESS");
            if (target == null) return;

            long now = System.nanoTime();
            if (IsTurnExpired(room, now)) {
                requester.WriteOne("/ERROR GUESS TURN_EXPIRED\n");
                return;
            }
            boolean correct = target.card.getConsonant().equals(guessedConsonant);
            long gameId = room.gameId;
            if (!correct && noDrawTurn) {
                room.turnPhase = CHOOSE_PENALTY;
                room.guessedCorrectlyThisTurn = false;
                OnGuessResolved(room, player, target.card, false);
                if (room.gameId != gameId) return;
                server.WriteRoom(room, TurnMessage(room));
                if (room.gameId == gameId) {
                    requester.WriteOne("공개할 자기 카드 한 장을 선택해 주세요.\n");
                    server.AppendText("[" + room.id() + "] /REVEAL_PENALTY 카드ID로 벌칙 카드를 공개합니다.");
                }
                return;
            }
            if (correct) {
                ExtendTurnDeadline(room, now);
                room.guessedCorrectlyThisTurn = true;
                if (player.hintCount < MAX_HINTS) {
                    player.hintCount++;
                    requester.WriteOne(GameMessages.hintState(room.id(), player.hintCount, player.hintUsedThisTurn));
                    if (room.gameId != gameId) return;
                }
                RevealCard(room, target.owner, target.card, "HAND", target.slot + 1);
            } else {
                FinishTurnWithDrawnCard(room, player, true);
            }
            if (room.gameId != gameId) return;

            // 오답으로 공개된 카드는 손패에 삽입한 뒤 같은 탈락 기준을 적용한다.
            JavaChatServer.GamePlayer affectedPlayer = correct ? target.owner : player;
            boolean newlyEliminated = affectedPlayer.eliminateIfHandOpen();
            OnGuessResolved(room, player, target.card, correct);
            if (room.gameId != gameId) return;
            if (correct) WriteTurnTime(room);
            if (room.gameId != gameId) return;
            if (newlyEliminated) AnnounceElimination(room, affectedPlayer, gameId);
            if (!correct) StartNextTurn(room, player, gameId);
        }
    }

    private void RevealCard(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer owner,
            Card card, String place, int slot) {
        card.open();
        WriteCardToPlayers(room, owner, card, place, slot);
    }

    private void WriteCardToPlayers(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer owner,
            Card card, String place, int slot) {
        long gameId = room.gameId;
        Vector<JavaChatServer.GamePlayer> recipients = new Vector<>(room.gamePlayers);
        for (JavaChatServer.GamePlayer recipient : recipients) {
            WriteCard(room, owner, recipient, card, place, slot);
            if (room.gameId != gameId) return;
        }
    }

    // 정답 카드 공개 또는 오답에 따른 단계 변경을 처리한 뒤 결과를 통지한다.
    private void OnGuessResolved(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player,
            Card target, boolean correct) {
        String result = "/GUESS_RESULT " + room.id() + " " + player.playerId + " "
                + target.getCardId() + " " + (correct ? "CORRECT" : "INCORRECT");
        if (FindOnlySurvivor(room) != null) result += " FINAL";
        server.WriteRoom(room, result + "\n");
    }

    private void AnnounceElimination(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player, long gameId) {
        String result = "/PLAYER_ELIMINATED " + room.id() + " " + player.playerId;
        if (FindOnlySurvivor(room) != null) result += " FINAL";
        server.WriteRoom(room, result + "\n");
        FinishGameIfOneSurvivor(room, gameId);
    }

    private JavaChatServer.GamePlayer FindOnlySurvivor(JavaChatServer.GameRoom room) {
        JavaChatServer.GamePlayer survivor = null;
        for (JavaChatServer.GamePlayer player : room.gamePlayers) {
            if (player.eliminated) continue;
            if (survivor != null) return null;
            survivor = player;
        }
        return survivor;
    }

    // 방 잠금 상태에서, 마지막 카드와 해당 결과를 보낸 뒤 승자를 확정한다.
    private void FinishGameIfOneSurvivor(JavaChatServer.GameRoom room, long gameId) {
        String winnerId;
        synchronized (roomsLock) {
            if (room.gameId != gameId || !server.hasRoom(room) || !"PLAYING".equals(room.gameState)) return;
            JavaChatServer.GamePlayer survivor = FindOnlySurvivor(room);
            if (survivor == null) return;

            room.cancelTurnTimeout();
            room.winnerPlayerId = survivor.playerId;
            winnerId = room.winnerPlayerId;
            room.gameState = GAME_FINISHED;
            room.turnPhase = TURN_FINISHED;
            room.turnPlayerId = "";
            room.guessedCorrectlyThisTurn = false;
        }
        WriteTurnTime(room);
        if (room.gameId != gameId) return;
        server.WriteRoom(room, "/GAME_OVER " + room.id() + " " + winnerId + "\n");
        if (room.gameId != gameId) return;
        // 승패를 알린 뒤 참가자는 유지하고 다음 판의 준비 상태로 돌아간다.
        synchronized (roomsLock) {
            room.ResetGameData();
        }
        server.WriteRoomState(room);
    }

    void RequestPlaceDrawnCard(JavaChatServer.UserService requester, int slot) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR PLACE_DRAWN NOT_IN_ROOM\n");
            return;
        }
        synchronized (room) {
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
            }
            JavaChatServer.GamePlayer player = room.findPlayer(requester);
            String error = GetTurnActionError(room, player);
            if (error == null && !"DRAW_DONE".equals(room.turnPhase)) {
                error = "DRAW_REQUIRED";
            }
            if (error == null && player.drawnCard == null) error = "NO_DRAWN_CARD";
            if (error == null && !player.selectDrawnCardSlot(slot)) error = "INVALID_SLOT";
            if (error != null) {
                requester.WriteOne("/ERROR PLACE_DRAWN " + error + "\n");
                return;
            }

            requester.WriteOne("/DRAWN_SLOT_SELECTED " + room.id() + " " + player.drawnCard.getCardId()
                    + " " + player.selectedDrawnSlot + "\n");
        }
    }

    void RequestTurnEnd(JavaChatServer.UserService requester) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR TURN_END NOT_IN_ROOM\n");
            return;
        }
        synchronized (room) {
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
            }
            JavaChatServer.GamePlayer player = room.findPlayer(requester);
            String error = GetTurnActionError(room, player);
            if (error == null) {
                if (CHOOSE_PENALTY.equals(room.turnPhase)) {
                    error = "PENALTY_REQUIRED";
                } else if (!GUESS_NO_DRAW.equals(room.turnPhase)
                        && (!"DRAW_DONE".equals(room.turnPhase) || player.drawnCard == null)) {
                    error = "DRAW_REQUIRED";
                }
            }
            if (error == null && !room.guessedCorrectlyThisTurn) error = "CORRECT_GUESS_REQUIRED";
            if (error != null) {
                requester.WriteOne("/ERROR TURN_END " + error + "\n");
                return;
            }

            long gameId = room.gameId;
            FinishTurnWithDrawnCard(room, player, false);
            StartNextTurn(room, player, gameId);
        }
    }

    void RequestRevealPenalty(JavaChatServer.UserService requester, String cardId) {
        JavaChatServer.GameRoom room = requester.currentRoomSnapshot();
        if (room == null) {
            requester.WriteOne("/ERROR REVEAL_PENALTY NOT_IN_ROOM\n");
            return;
        }
        synchronized (room) {
            synchronized (roomsLock) {
                if (!requester.isActiveIn(room)) return;
            }
            JavaChatServer.GamePlayer player = room.findPlayer(requester);
            String error = GetTurnActionError(room, player);
            int slot = -1;
            if (error == null) {
                if (!CHOOSE_PENALTY.equals(room.turnPhase)) {
                    error = "PENALTY_NOT_REQUIRED";
                } else {
                    slot = player.findHandSlot(cardId);
                    if (slot < 0) error = "INVALID_CARD";
                    else if (player.hand.get(slot).isOpened()) error = "ALREADY_OPEN";
                    else if (IsTurnExpired(room, System.nanoTime())) error = "TURN_EXPIRED";
                }
            }
            if (error != null) {
                requester.WriteOne("/ERROR REVEAL_PENALTY " + error + "\n");
                return;
            }

            FinishNoDrawTurnWithPenalty(room, player, slot, false);
        }
    }

    // 선택과 타임아웃은 같은 방 잠금에서 한 번만 턴을 끝낸다.
    private void FinishNoDrawTurnWithPenalty(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player,
            int slot, boolean timedOut) {
        long gameId = room.gameId;
        FinishTurnWithDrawnCard(room, player, false);
        if (gameId != room.gameId) return;
        if (slot >= 0) {
            RevealCard(room, player, player.hand.get(slot), "HAND", slot + 1);
            if (gameId != room.gameId) return;
        }
        boolean eliminated = player.eliminateIfHandOpen();
        if (timedOut) WriteTurnTimeout(room, player);
        if (gameId != room.gameId) return;
        if (eliminated) AnnounceElimination(room, player, gameId);
        StartNextTurn(room, player, gameId);
    }

    // 방 잠금 상태에서 호출한다. 손패 갱신을 끝낸 뒤 호출자가 다음 차례를 시작한다.
    private void FinishTurnWithDrawnCard(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player,
            boolean revealDrawnCard) {
        long gameId = room.gameId;
        room.turnPhase = TURN_FINISHED;
        room.guessedCorrectlyThisTurn = false;
        WriteTurnTime(room);
        if (room.gameId != gameId || player.drawnCard == null) return;

        if (revealDrawnCard) {
            RevealCard(room, player, player.drawnCard, "DRAWN", 0);
            if (room.gameId != gameId) return;
        }

        player.insertDrawnCard();
        Vector<JavaChatServer.GamePlayer> recipients = new Vector<>(room.gamePlayers);
        for (JavaChatServer.GamePlayer recipient : recipients) {
            WriteHand(room, player, recipient);
            if (room.gameId != gameId) return;
        }
    }

    // 양쪽 손패와 필요한 추리 결과를 보낸 뒤, 같은 방 잠금 안에서 호출한다.
    private void StartNextTurn(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer previousPlayer, long gameId) {
        JavaChatServer.GamePlayer nextPlayer = null;
        synchronized (roomsLock) {
            int previousIndex = room.gamePlayers.indexOf(previousPlayer);
            if (room.gameId != gameId || !server.hasRoom(room) || !"PLAYING".equals(room.gameState)
                    || !TURN_FINISHED.equals(room.turnPhase) || !previousPlayer.playerId.equals(room.turnPlayerId)
                    || previousIndex < 0) {
                return;
            }
            room.cancelTurnTimeout();
            for (JavaChatServer.GamePlayer player : room.gamePlayers) {
                if (!player.user.isActiveIn(room)) return;
            }
            int playerCount = room.gamePlayers.size();
            for (int offset = 1; offset < playerCount; offset++) {
                JavaChatServer.GamePlayer candidate = room.gamePlayers.get((previousIndex + offset) % playerCount);
                if (!candidate.eliminated) {
                    nextPlayer = candidate;
                    break;
                }
            }
            if (nextPlayer == null) return;

            BeginTurn(room, nextPlayer);
        }

        String turn = TurnMessage(room);
        Vector<JavaChatServer.GamePlayer> recipients = new Vector<>(room.gamePlayers);
        for (JavaChatServer.GamePlayer player : recipients) {
            player.user.WriteOne(turn);
            if (room.gameId != gameId) return;
        }
        WriteTurnTime(room);
    }

    // 덱 소진 여부는 차례를 시작할 때 한 번 결정하며, 두 단계 모두 같은 시간을 받는다.
    private void BeginTurn(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player) {
        room.turnNumber++;
        room.turnPlayerId = player.playerId;
        player.hintUsedThisTurn = false;
        room.turnPhase = room.deck().isEmpty() ? GUESS_NO_DRAW : "WAIT_DRAW";
        ScheduleTurnTimeout(room, System.nanoTime() + TURN_LIMIT_NANOS);
    }

    private boolean IsTurnExpired(JavaChatServer.GameRoom room, long now) {
        return room.turnTimeoutTask != null && now - room.turnDeadlineNanos >= 0;
    }

    private void ExtendTurnDeadline(JavaChatServer.GameRoom room, long now) {
        long remaining = room.turnDeadlineNanos - now;
        long extended = Math.min(remaining + CORRECT_GUESS_EXTENSION_NANOS, TURN_LIMIT_NANOS);
        long deadline = now + extended;
        if (deadline != room.turnDeadlineNanos) ScheduleTurnTimeout(room, deadline);
    }

    // 호출자는 방 잠금을 유지한다. 예약은 이 판, 이 차례, 이 마감에만 유효하다.
    private void ScheduleTurnTimeout(JavaChatServer.GameRoom room, long deadline) {
        room.cancelTurnTimeout();
        room.turnDeadlineNanos = deadline;
        long gameId = room.gameId;
        long turnNumber = room.turnNumber;
        long delay = Math.max(0, deadline - System.nanoTime());
        room.turnTimeoutTask = turnScheduler.schedule(
                () -> HandleTurnTimeout(room, gameId, turnNumber, deadline), delay, TimeUnit.NANOSECONDS);
    }

    private void HandleTurnTimeout(JavaChatServer.GameRoom room, long gameId, long turnNumber, long deadline) {
        synchronized (room) {
            boolean noDrawTurn = GUESS_NO_DRAW.equals(room.turnPhase) || CHOOSE_PENALTY.equals(room.turnPhase);
            if (room.gameId != gameId || room.turnNumber != turnNumber || room.turnDeadlineNanos != deadline
                    || !IsTurnExpired(room, System.nanoTime())
                    || (!noDrawTurn && !"WAIT_DRAW".equals(room.turnPhase) && !"DRAW_DONE".equals(room.turnPhase))) {
                return;
            }

            JavaChatServer.GamePlayer currentPlayer = null;
            synchronized (roomsLock) {
                if (!server.hasRoom(room) || !"PLAYING".equals(room.gameState)) return;
                for (JavaChatServer.GamePlayer player : room.gamePlayers) {
                    if (!player.user.isActiveIn(room)) return;
                    if (!player.eliminated && player.playerId.equals(room.turnPlayerId)) currentPlayer = player;
                }
            }
            if (currentPlayer == null) return;

            if (noDrawTurn) {
                FinishNoDrawTurnWithPenalty(room, currentPlayer, currentPlayer.randomHiddenHandSlot(), true);
                return;
            }

            // 시간 초과 시 뽑은 카드는 기존 공개 상태를 유지한 채 손패에 넣는다.
            FinishTurnWithDrawnCard(room, currentPlayer, false);
            if (room.gameId != gameId) return;
            WriteTurnTimeout(room, currentPlayer);
            StartNextTurn(room, currentPlayer, gameId);
        }
    }

    private void WriteTurnTimeout(JavaChatServer.GameRoom room, JavaChatServer.GamePlayer player) {
        server.WriteRoom(room, "/TURN_TIMEOUT " + room.id() + " " + player.playerId + "\n");
    }
}
