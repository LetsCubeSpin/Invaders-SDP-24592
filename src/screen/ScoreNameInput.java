package screen;

import java.awt.event.KeyEvent;
import java.util.Objects;

import audio.AudioManager;
import engine.Cooldown;
import engine.InputManager;

/** Owns the editable name and input state for a high-score entry. */
final class ScoreNameInput {
    private static final int FIRST_CHAR = 65;
    private static final int LAST_CHAR = 90;

    private final char[] characters = "AAA".toCharArray();
    private final Cooldown selectionCooldown;
    private int selectedPosition;

    ScoreNameInput(final Cooldown selectionCooldown) {
        this.selectionCooldown = Objects.requireNonNull(selectionCooldown,
                "selectionCooldown");
        this.selectionCooldown.reset();
    }

    void update(final InputManager inputManager, final int hovered,
            final int clicked) {
        if (hovered >= 0)
            this.selectedPosition = hovered;
        if (clicked >= 0) {
            this.selectedPosition = clicked;
            this.characters[clicked] = this.characters[clicked] == LAST_CHAR
                    ? FIRST_CHAR : (char) (this.characters[clicked] + 1);
            AudioManager.playSFX("audio/sfx/name_char_change.wav");
        }
        if (this.selectionCooldown.checkFinished()) {
            if (inputManager.isKeyDown(KeyEvent.VK_RIGHT)) {
                this.selectedPosition = this.selectedPosition == 2 ? 0
                        : this.selectedPosition + 1;
                this.selectionCooldown.reset();
                AudioManager.playSFX("audio/sfx/name_cursor_move.wav");
            }
            if (inputManager.isKeyDown(KeyEvent.VK_LEFT)) {
                this.selectedPosition = this.selectedPosition == 0 ? 2
                        : this.selectedPosition - 1;
                this.selectionCooldown.reset();
                AudioManager.playSFX("audio/sfx/name_cursor_move.wav");
            }
            if (inputManager.isKeyDown(KeyEvent.VK_UP)) {
                this.characters[this.selectedPosition] =
                        (char) (this.characters[this.selectedPosition]
                                == LAST_CHAR ? FIRST_CHAR
                        : this.characters[this.selectedPosition] + 1);
                this.selectionCooldown.reset();
                AudioManager.playSFX("audio/sfx/name_char_change.wav");
            }
            if (inputManager.isKeyDown(KeyEvent.VK_DOWN)) {
                this.characters[this.selectedPosition] =
                        (char) (this.characters[this.selectedPosition]
                                == FIRST_CHAR ? LAST_CHAR
                        : this.characters[this.selectedPosition] - 1);
                this.selectionCooldown.reset();
                AudioManager.playSFX("audio/sfx/name_char_change.wav");
            }
        }
    }

    String getName() {
        return new String(this.characters);
    }

    char[] getCharacters() {
        return this.characters.clone();
    }

    int getSelectedPosition() {
        return this.selectedPosition;
    }
}
