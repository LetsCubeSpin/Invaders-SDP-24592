package screen;

import audio.AudioManager;
import engine.DrawManager;
import entity.Ship;
import story.StoryProgress;
import story.StoryQuestion;
import story.StoryScript;
import story.StorySpeaker;
import story.Typewriter;

/** Owns the dialogue and choice sequence around a story stage. */
final class StorySequenceController {

    private static final int GO_MILLIS = 900;
    private static final double CHARS_PER_SECOND = 30;
    private static final int FORWARD_SPEED = 3;
    private static final int CHOICE_HOLD_MILLIS = 800;

    private enum IntroPhase { NONE, DIALOGUE, GO }

    private enum QuestionPhase { NONE, LEAD, TYPING, CHOOSING, DONE }

    private int stage;
    private StoryProgress progress;
    private IntroPhase introPhase = IntroPhase.NONE;
    private Typewriter introTypewriter;
    private int introBoss = -1;
    private long introStartMillis;
    private long goStartMillis;
    private boolean introSpaceWasDown = true;
    private boolean choiceEnabled;
    private QuestionPhase questionPhase = QuestionPhase.NONE;
    private StoryQuestion question;
    private Typewriter questionTypewriter;
    private boolean questionSpaceWasDown = true;
    private int choice = -1;
    private long choiceMadeMillis;

    void start(final int stage, final StoryProgress progress) {
        this.stage = stage;
        this.progress = progress;
        String line = StoryScript.stageIntroLine(stage, progress);
        this.introBoss = -1;
        if (progress != null) {
            int boss = progress.portraitBossForStage(stage);
            String bossLine = boss < 0 ? null
                    : StoryScript.bossIntroLine(stage, boss);
            if (bossLine != null) {
                line = bossLine;
                this.introBoss = boss;
            }
        }
        if (line != null) {
            this.introPhase = IntroPhase.DIALOGUE;
            this.introTypewriter = new Typewriter(line, CHARS_PER_SECOND);
        }
    }

    boolean isIntroHolding() {
        return this.introPhase == IntroPhase.DIALOGUE;
    }

    boolean isIntroActive() {
        return this.introPhase != IntroPhase.NONE;
    }

    void holdForIntro(final long now) {
        if (isIntroHolding())
            this.introStartMillis = now;
    }

    /**
     * Advances the intro and returns true when the game should start now.
     */
    boolean updateIntro(final boolean spaceDown, final long now) {
        if (this.introPhase == IntroPhase.NONE)
            return false;
        boolean spacePressed = spaceDown && !this.introSpaceWasDown;
        this.introSpaceWasDown = spaceDown;
        switch (this.introPhase) {
        case DIALOGUE:
            this.introTypewriter.start(now);
            if (spacePressed) {
                if (this.introTypewriter.isDone(now)) {
                    this.introPhase = IntroPhase.GO;
                    this.goStartMillis = now;
                    return true;
                }
                this.introTypewriter.finish();
            }
            break;
        case GO:
            if (now - this.goStartMillis >= GO_MILLIS)
                this.introPhase = IntroPhase.NONE;
            break;
        default:
            break;
        }
        return false;
    }

    void setChoiceEnabled(final boolean enabled) {
        this.choiceEnabled = enabled;
    }

    int getChoice() {
        return this.choice;
    }

    boolean updateQuestion(final long now, final boolean spaceDown,
            final boolean forwardDown, final boolean leftDown,
            final boolean rightDown, final boolean stageCleared,
            final Ship ship, final int width, final int height,
            final Runnable clampShipPosition) {
        boolean spacePressed = spaceDown && !this.questionSpaceWasDown;
        this.questionSpaceWasDown = spaceDown;
        if (!this.choiceEnabled || !stageCleared || this.progress == null)
            return false;

        if (this.questionPhase == QuestionPhase.NONE) {
            int firstChoice = this.stage == StoryProgress.FIRST_QUESTION_STAGE
                    ? 0 : this.progress.getFirstChoice();
            this.question = StoryScript.question(this.stage, firstChoice);
            if (this.question == null)
                return false;
            String lead = this.question.getLead();
            this.questionPhase = lead == null
                    ? QuestionPhase.TYPING : QuestionPhase.LEAD;
            this.questionTypewriter = new Typewriter(
                    lead == null ? this.question.getText() : lead,
                    CHARS_PER_SECOND);
            this.questionTypewriter.start(now);
            return true;
        }

        switch (this.questionPhase) {
        case LEAD:
            if (spacePressed) {
                if (this.questionTypewriter.isDone(now)) {
                    this.questionPhase = QuestionPhase.TYPING;
                    this.questionTypewriter = new Typewriter(
                            this.question.getText(), CHARS_PER_SECOND);
                    this.questionTypewriter.start(now);
                    AudioManager.playSFX("audio/sfx/menu_select.wav");
                } else {
                    this.questionTypewriter.finish();
                }
            }
            return true;
        case TYPING:
            if (spacePressed) {
                if (this.questionTypewriter.isDone(now)) {
                    this.questionPhase = QuestionPhase.CHOOSING;
                    AudioManager.playSFX("audio/sfx/menu_select.wav");
                } else {
                    this.questionTypewriter.finish();
                }
            }
            return true;
        case CHOOSING:
            flyShipToChoose(now, forwardDown, leftDown, rightDown,
                    ship, width, height, clampShipPosition);
            return true;
        case DONE:
            return now - this.choiceMadeMillis < CHOICE_HOLD_MILLIS;
        default:
            return false;
        }
    }

    private void flyShipToChoose(final long now, final boolean forwardDown,
            final boolean leftDown, final boolean rightDown, final Ship ship,
            final int width, final int height,
            final Runnable clampShipPosition) {
        boolean isRightBorder = ship.getPositionX() + ship.getWidth()
                + ship.getSpeed() > width - 1;
        boolean isLeftBorder = ship.getPositionX() - ship.getSpeed() < 1;
        if (rightDown && !isRightBorder)
            ship.moveRight();
        if (leftDown && !isLeftBorder)
            ship.moveLeft();
        clampShipPosition.run();
        if (forwardDown)
            ship.setPositionY(ship.getPositionY() - FORWARD_SPEED);
        if (ship.getPositionY() <= height / 2 + height / 12) {
            this.choice = shipSide(ship, width);
            this.questionPhase = QuestionPhase.DONE;
            this.choiceMadeMillis = now;
            AudioManager.playSFX("audio/sfx/menu_select.wav");
        }
    }

    private static int shipSide(final Ship ship, final int width) {
        int center = ship.getPositionX() + ship.getWidth() / 2;
        return center < width / 2 ? 0 : 1;
    }

    boolean hasQuestionToDraw() {
        return this.questionPhase != QuestionPhase.NONE;
    }

    void drawIntro(final DrawManager drawManager, final Screen screen,
            final boolean bonusLife, final int separationLineHeight) {
        long now = System.currentTimeMillis();
        int height = screen.getHeight();
        drawManager.drawCountDown(screen, this.stage,
                this.introPhase == IntroPhase.GO ? 0 : 4, bonusLife);
        drawManager.drawHorizontalLine(screen, height / 2 - height / 12);
        drawManager.drawHorizontalLine(screen, height / 2 + height / 12);
        if (this.introPhase == IntroPhase.DIALOGUE && this.introBoss >= 0) {
            drawManager.drawStoryBossDialogue(screen, this.introBoss,
                    StoryProgress.isEnhancedBoss(this.stage, this.introBoss),
                    StoryScript.bossName(this.introBoss),
                    this.introTypewriter.getText(),
                    this.introTypewriter.visibleLength(now),
                    this.introTypewriter.isDone(now), separationLineHeight,
                    (now - this.introStartMillis) / 1000.0, now);
        } else if (this.introPhase == IntroPhase.DIALOGUE) {
            drawManager.drawStoryDialogue(screen, StoryScript.pilotName(),
                    this.introTypewriter.getText(),
                    this.introTypewriter.visibleLength(now),
                    this.introTypewriter.isDone(now), now);
        }
    }

    void drawQuestion(final DrawManager drawManager, final Screen screen,
            final Ship ship, final int separationLineHeight) {
        long now = System.currentTimeMillis();
        int firstChoice = this.stage == StoryProgress.FIRST_QUESTION_STAGE
                || this.progress == null ? 0 : this.progress.getFirstChoice();
        StorySpeaker speaker = StoryScript.questionSpeaker(this.stage,
                firstChoice);
        if (this.questionPhase == QuestionPhase.LEAD) {
            drawManager.drawStoryNotice(screen,
                    this.questionTypewriter.getText(),
                    this.questionTypewriter.visibleLength(now),
                    this.questionTypewriter.isDone(now),
                    separationLineHeight, now);
        } else if (this.questionPhase == QuestionPhase.TYPING) {
            boolean done = this.questionTypewriter.isDone(now);
            drawManager.drawStoryQuestionDialogue(screen, speaker,
                    this.questionTypewriter.getText(),
                    this.questionTypewriter.visibleLength(now), !done, done,
                    separationLineHeight, now);
        } else if (this.questionPhase == QuestionPhase.CHOOSING
                || this.questionPhase == QuestionPhase.DONE) {
            String line = this.questionTypewriter.getText();
            drawManager.drawStoryQuestionDialogue(screen, speaker, line,
                    line.length(), false, false, separationLineHeight, now);
            drawManager.drawStoryChoices(screen,
                    new String[] { this.question.getTitle(0),
                            this.question.getTitle(1) },
                    new String[] { this.question.getDetail(0),
                            this.question.getDetail(1) },
                    shipSide(ship, screen.getWidth()), this.choice, now);
        }
    }
}
