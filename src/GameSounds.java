import java.io.File;
import java.net.URL;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

// 게임 알림, 카드 동작, 남은 시간의 효과음을 각각 재생한다.
public class GameSounds {
    enum Sound {
        GAME_START("01_game_start.wav"), MY_TURN("02_my_turn.wav"),
        GUESS_SUCCESS("03_guess_success.wav"), GUESS_FAILURE("04_guess_failure.wav"),
        ELIMINATED("05_eliminated.wav"), YOU_WIN("08_you_win.wav"), YOU_LOSE("09_you_lose.wav"),
        CARD_DRAW("11_card_draw.wav"), CARD_FLIP("12_card_flip.wav"), TIMER("13_timer_tick_loop.wav"),
        BUTTON("button_click.wav"), CARD_SELECT("card_click.wav"),
        LOBBY("lobby_loop.wav"), ROOM("room_loop.wav");

        final String file;
        Sound(String file) { this.file = file; }
    }

    private final Map<Sound, Clip> clips = new EnumMap<>(Sound.class);
    private final EnumSet<Sound> unavailable = EnumSet.noneOf(Sound.class);
    private Clip eventClip;
    private Clip cardClip;
    private Clip timerClip;
    private Sound eventSound;
    private boolean ticking;
    private boolean closed;
    private boolean finalResultOnly;
    private long lastFlipAt;

    private Clip clip(Sound sound, float gain) {
        if (closed || unavailable.contains(sound)) return null;
        if (clips.containsKey(sound)) return clips.get(sound);
        Clip result = load(sound, gain);
        if (result == null) unavailable.add(sound);
        else clips.put(sound, result);
        return result;
    }

    private Clip load(Sound sound, float gain) {
        Clip loaded = null;
        try {
            URL source = GameSounds.class.getResource("/sounds/" + sound.file);
            if (source == null) {
                File file = new File("src/sounds", sound.file);
                if (!file.isFile()) file = new File("sounds", sound.file);
                source = file.toURI().toURL();
            }
            try (AudioInputStream stream = AudioSystem.getAudioInputStream(source)) {
                loaded = AudioSystem.getClip();
                loaded.open(stream);
            }
            if (loaded.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl volume = (FloatControl)loaded.getControl(FloatControl.Type.MASTER_GAIN);
                volume.setValue(Math.max(volume.getMinimum(), Math.min(volume.getMaximum(), gain)));
            }

            return loaded;
        } catch (Exception e) {
            if (loaded != null) loaded.close();

            System.err.println("효과음을 재생할 수 없습니다: " + sound.file + " (" + e.getMessage() + ")");
            return null;
        }
    }

    private boolean muted;
    private boolean resultPending;
    private Clip clickClip;
    private Sound music;
    private final EnumSet<Sound> loading = EnumSet.noneOf(Sound.class);
    private final javax.swing.Timer resumeMusic = new javax.swing.Timer(2400, e -> {
        ((javax.swing.Timer)e.getSource()).stop();
        playMusic();
    });

    boolean isMuted() { return muted; }

    void toggleMute() {
        muted = !muted;
        if (muted) {
            stopTimer();
            for (Clip clip : clips.values()) stop(clip);
        } else {
            playMusic();
            click(false);
        }
    }

    void click(boolean card) {
        if (muted || closed || resultPending || resumeMusic.isRunning()) return;
        stop(clickClip);
        clickClip = clip(card ? Sound.CARD_SELECT : Sound.BUTTON, -6f);
        start(clickClip);
    }

    void setMusic(Sound next) {
        if (music == next || closed) return;
        stop(clips.get(music));
        music = next;
        playMusic();
    }

    // 긴 음원은 화면 처리를 막지 않도록 따로 읽고, 현재 화면의 곡만 재생한다.
    private void playMusic() {
        if (music == null || resultPending || closed || muted || resumeMusic.isRunning() || unavailable.contains(music)) return;
        Clip track = clips.get(music);
        if (track != null) {
            if (!track.isRunning()) track.loop(Clip.LOOP_CONTINUOUSLY);
            return;
        }
        final Sound requested = music;
        if (!loading.add(requested)) return;
        new javax.swing.SwingWorker<Clip, Void>() {
            protected Clip doInBackground() {
                return load(requested, requested == Sound.LOBBY ? -19f : -23f);
            }
            protected void done() {
                loading.remove(requested);
                try {
                    Clip loaded = get();
                    if (loaded == null) unavailable.add(requested);
                    else if (closed || clips.containsKey(requested)) loaded.close();
                    else {
                        clips.put(requested, loaded);
                        if (music == requested) playMusic();
                    }
                } catch (Exception ex) {
                    unavailable.add(requested);
                    System.err.println(ex);
                }
            }
        }.execute();
    }

    private void stop(Clip clip) { if (clip != null) clip.stop(); }

    private void start(Clip clip) {
        if (muted || closed || clip == null) return;
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    void playEvent(GameEventOverlay.Event event) {
        if (event == GameEventOverlay.Event.GAME_START) finalResultOnly = false;
        boolean result = event == GameEventOverlay.Event.YOU_WIN || event == GameEventOverlay.Event.YOU_LOSE;
        if (finalResultOnly && !result) return;
        if (result) {
            waitForGameResult();
            resultPending = false;
            resumeMusic.restart();
        }
        Sound sound;
        switch (event) {
        case GAME_START: sound = Sound.GAME_START; break;
        case MY_TURN: sound = Sound.MY_TURN; break;
        case GUESS_SUCCESS: sound = Sound.GUESS_SUCCESS; break;
        case GUESS_FAILURE: sound = Sound.GUESS_FAILURE; break;
        case ELIMINATED: sound = Sound.ELIMINATED; break;
        case YOU_WIN: sound = Sound.YOU_WIN; break;
        case YOU_LOSE: sound = Sound.YOU_LOSE; break;
        case TIME_OUT:
        case GAME_ABORT:
            reset(false);
            return;
        default: return;
        }
        stop(eventClip);
        if (event == GameEventOverlay.Event.YOU_WIN || event == GameEventOverlay.Event.YOU_LOSE
                || event == GameEventOverlay.Event.ELIMINATED || event == GameEventOverlay.Event.GAME_START) {
            stop(cardClip);
            stopTimer();
        }
        eventSound = sound;
        eventClip = clip(sound, -3.0f);
        start(eventClip);
    }

    void waitForGameResult() {
        resultPending = true;
        finalResultOnly = true;
        stop(clips.get(music));
        stop(clickClip);
        stop(eventClip);
        stop(cardClip);
        stopTimer();
    }

    void playDraw() { playCard(Sound.CARD_DRAW); }

    void playFlip() {
        long now = System.nanoTime();
        if (now - lastFlipAt < 80_000_000L) return;
        lastFlipAt = now;
        playCard(Sound.CARD_FLIP);
    }

    private void playCard(Sound sound) {
        if (finalResultOnly) return;
        stop(cardClip);
        cardClip = clip(sound, -9.0f);
        start(cardClip);
    }

    void updateTimer(boolean shouldTick) {
        if (muted || !shouldTick || finalResultOnly) { stopTimer(); return; }
        if (ticking || closed) return;
        timerClip = clip(Sound.TIMER, -3.0f);
        if (timerClip == null) return;
        timerClip.setFramePosition(0);
        timerClip.loop(Clip.LOOP_CONTINUOUSLY);
        ticking = true;
    }

    void stopTimer() {
        stop(timerClip);
        ticking = false;
    }

    void reset(boolean keepResult) {
        stopTimer();
        stop(cardClip);
        lastFlipAt = 0;
        if (!keepResult) {
            stop(eventClip);
            eventSound = null;
            finalResultOnly = false;
            if (resultPending || resumeMusic.isRunning()) {
                resultPending = false;
                resumeMusic.stop();
                playMusic();
            }
        }
    }

    void close() {
        closed = true;
        reset(false);
        for (Clip clip : clips.values()) clip.close();
        clips.clear();
    }
}
