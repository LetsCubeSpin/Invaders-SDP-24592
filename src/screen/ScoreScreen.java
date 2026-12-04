package screen;

import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import campaign.CampaignStageData;
import engine.Core;
import engine.GameState;
import engine.LanguageManager;
import engine.Score;
import audio.AudioManager;
import records.AchievementUnlock;
import records.RecordsService;
import records.RunStats;

/**
 * Implements the score screen.
 *
 * @author <a href="mailto:RobertoIA1987@gmail.com">Roberto Izquierdo Amo</a>
 *
 */
public class ScoreScreen extends MenuScreen {

	/** Milliseconds between changes in user selection. */
	private static final int SELECTION_TIME = 200;
	/** Maximum number of high scores. */
	private static final int MAX_HIGH_SCORE_NUM = 7;
	/** How long each page of new achievements stays before the next. */
	static final long ACHIEVEMENT_PAGE_MILLIS = 3000;

	/** Level (stage) that was being played when the game ended. */
	private int level;
	/** Checks if the last stage was failed (no lives left). */
	private boolean stageFailed;
    private final List<AchievementUnlock> runUnlocks;
    /** When the screen was made, for turning the pages of new achievements. */
    private final long createdAt = System.currentTimeMillis();
  /** Checks if every campaign stage was cleared. */
  private boolean gameCleared;
	/** Checks if the game that just ended was the infinite mode. */
	private boolean infiniteMode;
    /** Text describing the mode played: difficulty (campaign) or infinite. */
    private String modeLabel;
	/** Current score. */
	private int score;
	/** Player lives left. */
	private int livesRemaining;
	/** Bullets that hit an enemy ship divided by bullets fired, from 0 to 1. */
	private double accuracy;
	/** Total ships destroyed by the player. */
	private int shipsDestroyed;
	/** List of past high scores. */
	private List<Score> highScores;
	/** Checks if current score is a new high score. */
	private boolean isNewRecord;
	/** Player name for record input. */
	private char[] name;
	/** Editable high-score name and its selection state. */
	private final ScoreNameInput nameInput;

	/**
	 * Constructor, establishes the properties of the screen.
	 *
	 * @param width
	 *            Screen width.
	 * @param height
	 *            Screen height.
	 * @param fps
	 *            Frames per second, frame rate at which the game is run.
	 * @param state
	 *            Current game state.
	 */
    public ScoreScreen(final int width, final int height, final int fps, final GameState state) {
        this(width,height,fps,state,false,Collections.<AchievementUnlock>emptyList());
    }
    public ScoreScreen(final int width, final int height, final int fps,
            final GameState state, final boolean infiniteMode) {
        this(width,height,fps,state,infiniteMode,Collections.<AchievementUnlock>emptyList());
    }
    public ScoreScreen(final int width, final int height, final int fps,
            final GameState state, final List<AchievementUnlock> unlocks) {
        this(width,height,fps,state,false,unlocks);
    }
    /**
     * Without the run statistics, the accuracy shown is 0.
     *
     * <p>For tests only. A real run must pass its statistics to the
     * constructor that takes {@link RunStats}; otherwise the score screen
     * shows 0% accuracy without any error.</p>
     */
    public ScoreScreen(final int width, final int height, final int fps,
            final GameState gameState, final boolean infiniteMode, final List<AchievementUnlock> unlocks) {
        this(width,height,fps,gameState,infiniteMode,unlocks,RunStats.EMPTY);
    }
    /**
     * Shows the results of a run.
     *
     * @param stats
     *            Statistics of the run, whose accuracy is shown, so the
     *            score screen and the saved record agree.
     */
    public ScoreScreen(final int width, final int height, final int fps,
            final GameState gameState, final boolean infiniteMode, final List<AchievementUnlock> unlocks,
            final RunStats stats) {
        super(width,height,fps);
        if (stats == null)
            throw new IllegalArgumentException("stats must not be null.");
        this.accuracy = stats.getAccuracy();
        this.runUnlocks = new ArrayList<AchievementUnlock>(unlocks);

		this.infiniteMode = infiniteMode;
        this.modeLabel = infiniteMode ? LanguageManager.get("mode.infinite") : LanguageManager.get("mode.easy");
		this.level = gameState.getLevel();
		this.stageFailed = gameState.getLivesRemaining() == 0;
        this.gameCleared = !this.infiniteMode && !this.stageFailed
                && gameState.getLevel() > CampaignStageData.getTotalStages();
		this.score = gameState.getScore();
		this.livesRemaining = gameState.getLivesRemaining();
		this.shipsDestroyed = gameState.getShipsDestroyed();
		this.isNewRecord = false;
		this.nameInput = new ScoreNameInput(Core.getCooldown(SELECTION_TIME));

		try {
			this.highScores = Core.getFileManager().loadHighScores();
			if (highScores.size() < MAX_HIGH_SCORE_NUM
					|| highScores.get(highScores.size() - 1).getScore()
					< this.score)
				this.isNewRecord = true;

		} catch (IOException e) {
			logger.warning("Couldn't load high scores!");
		}

		if (this.livesRemaining > 0){
			AudioManager.playBGM("audio/bgm/music_end_victory.wav");
		} else {
			AudioManager.playBGM("audio/bgm/music_end_defeat.wav");
		}

        if (this.isNewRecord) {
            AudioManager.playSFX("audio/sfx/new_record.wav");
        }

        RecordsService recordsService = Core.getRecordsService();
        if (recordsService != null) {
            // The run is over: its notices give way to the list of unlocks below.
            hud.AchievementToast.of(recordsService).clear();
            boolean hasNewAchievement = false;
            AchievementUnlock achievement;
            while ((achievement = recordsService.pollNotification()) != null) {
                if (this.runUnlocks.contains(achievement)) {
                    hasNewAchievement = true;
                }
            }
            if (hasNewAchievement && !this.isNewRecord) {
                AudioManager.playSFX("audio/sfx/achievement_unlock.wav");
            }
        }


	}

	/**
	 * Starts the action.
	 *
	 * @return Next screen code.
	 */
	public final int run() {
		super.run();

		return this.returnCode;
	}

	/**
	 * Updates the elements on screen and checks for events.
	 */
	protected final void update() {
		super.update();

		draw();
		if (this.inputDelay.checkFinished()) {
			handleNavigationInput();
			handleNameInput();
		}

	}

	/** Handles leaving the results screen or starting another run. */
	private void handleNavigationInput() {
		if (backPressed || clicked == BACK) {
			// Return to main menu.
			AudioManager.playSFX("audio/sfx/menu_back.wav");
			this.returnCode = 1;
			this.isRunning = false;
			if (this.isNewRecord)
				saveScore();
		} else if (confirmPressed || inputManager.isKeyDown(KeyEvent.VK_SPACE) || clicked == NEXT) {
			// Play again.
			AudioManager.playSFX("audio/sfx/menu_select.wav");
			LanguageManager.resetToEnglish();
			// The infinite mode (8) restarts itself instead of the campaign.
			this.returnCode = this.infiniteMode ? 8 : 2;
			this.isRunning = false;
			if (this.isNewRecord)
				saveScore();
		}
	}

	/** Handles mouse and keyboard input for a new high-score name. */
	private void handleNameInput() {
		if (this.isNewRecord)
			this.nameInput.update(this.inputManager, this.hovered, this.clicked);
	}

	/**
	 * Saves the score as a high score.
	 */
	private void saveScore() {
		highScores.add(new Score(this.nameInput.getName(), score));
		Collections.sort(highScores);
		if (highScores.size() > MAX_HIGH_SCORE_NUM)
			highScores.remove(highScores.size() - 1);

		try {
			Core.getFileManager().saveHighScores(highScores);
		} catch (IOException e) {
			logger.warning("Couldn't load high scores!");
		}
	}
	/**
	 * @param achievementCount
	 *            Number of achievements the run unlocked.
	 * @param elapsedMillis
	 *            Time since the screen opened.
	 * @return the page of new achievements to show: the pages take turns,
	 *         each staying {@link #ACHIEVEMENT_PAGE_MILLIS}.
	 */
	static int achievementPage(final int achievementCount, final long elapsedMillis) {
		int pages = engine.DrawManager.getResultAchievementPageCount(achievementCount);
		return (int) (Math.max(0, elapsedMillis) / ACHIEVEMENT_PAGE_MILLIS % pages);
	}

	/**
	 * Draws the elements associated with the screen.
	 */
	private void draw() {
		drawManager.initDrawing(this);
        float accuracy = (float) this.accuracy;
        if (!this.runUnlocks.isEmpty()) {
            drawManager.drawAchievementResults(this,this.score,this.livesRemaining,
                    this.shipsDestroyed,accuracy,this.isNewRecord,
                    this.nameInput.getCharacters(),this.nameInput.getSelectedPosition(),
                    this.runUnlocks,this.inputDelay.checkFinished(),
                    this.stageFailed && !this.infiniteMode ? this.level : 0, this.gameCleared,
                    this.modeLabel, achievementPage(this.runUnlocks.size(),
                            System.currentTimeMillis() - this.createdAt));
            drawManager.completeDrawing(this); return;
        }

		drawManager.drawGameOver(this, this.inputDelay.checkFinished(),
				this.isNewRecord,this.gameCleared);
		if (this.stageFailed && !this.infiniteMode)
			drawManager.drawStageFailed(this, this.level, this.isNewRecord);
        drawManager.drawResults(this, this.score, this.livesRemaining,
                this.shipsDestroyed, accuracy, this.isNewRecord);
        drawManager.drawModeLabel(this, this.modeLabel, this.isNewRecord);

		if (this.isNewRecord)
			drawManager.drawNameInput(this, this.nameInput.getCharacters(),
					this.nameInput.getSelectedPosition());

		drawManager.completeDrawing(this);
	}

}
