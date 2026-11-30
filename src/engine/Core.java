package engine;

import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Objects;
import java.util.function.Consumer;

import screen.GameModeScreen;

import java.util.UUID;
import records.RunMode;
import records.RunSession;
import records.RunRecord;
import records.RunRecordFormatter;
import records.RecordsService;
import level.LevelDefinition;
import audio.AudioControls;
import screen.AudioControlScreen;
import screen.GameScreen;
import screen.HighScoreScreen;
import screen.InfiniteGameScreen;
import screen.ScoreScreen;
import screen.Screen;
import screen.TitleScreen;
import entity.ShipType;
import screen.PlayerRecordsScreen;
import campaign.CampaignStageData;
import campaign.CampaignManager;
import screen.SettingsScreen;
import screen.ShipColorScreen;
import screen.ControlsSettingsScreen;
import screen.StoryNarrationScreen;
import screen.TimeAttackResultScreen;
import story.DialogueStoryScenes;
import story.Ending;
import story.EndingCollection;
import story.PlaceholderStoryScenes;
import story.StoryProgress;
import story.StoryRoute;
import story.StoryScenes;
import story.StoryScript;
import audio.EndingBgm;
import event.AllEndingsSeenEvent;
import event.EndingReachedEvent;
import event.GameplayEventListener;
import event.GameplayEventPublisher;

/**
 * Implements core game logic.
 *
 * @author <a href="mailto:RobertoIA1987@gmail.com">Roberto Izquierdo Amo</a>
 *
 */
public final class Core {
	/** Width of current screen. */
	private static final int WIDTH = 448;
	/** Height of current screen. */
	private static final int HEIGHT = 520;
	/** Max fps of current screen. */
	private static final int FPS = 60;

	/** Max lives. */
	private static final int MAX_LIVES = 3;
	/** Levels between extra life. */
	private static final int EXTRA_LIFE_FRECUENCY = 3;

	/** Frame to draw screens on. */
	private static Frame frame;
	/** Screen currently shown. */
	private static Screen currentScreen;
	private static RecordsService recordsService;
	/** Story endings seen so far, shared by every story run. */
	private static EndingCollection endings;
	/** Application logger. */
	private static final Logger LOGGER = Logger.getLogger(Core.class
			.getSimpleName());
	/** Logger handler for printing to disk. */
	private static Handler fileHandler;
	/** Logger handler for printing to console. */
	private static ConsoleHandler consoleHandler;

	/**
	 * Test implementation.
	 *
	 * @param args
	 *             Program args, ignored.
	 */
	public static void main(final String[] args) {
		run();
	}

	/** Starts the game. */
	public static void run() {
		LanguageManager.resetToEnglish();
		try {
			LOGGER.setUseParentHandlers(false);

			MinimalFormatter formatter = new MinimalFormatter();
			fileHandler = new FileHandler("log");
			fileHandler.setFormatter(formatter);

			consoleHandler = new ConsoleHandler();
			consoleHandler.setFormatter(formatter);
			for (Handler handler : Logger.getLogger("").getHandlers()) {
				if (handler instanceof ConsoleHandler)
					handler.setFormatter(formatter);
			}

			LOGGER.addHandler(fileHandler);
			LOGGER.addHandler(consoleHandler);
			LOGGER.setLevel(Level.ALL);

		} catch (Exception e) {
			// TODO handle exception
			e.printStackTrace();
		}
		AudioControls.applySettings();

		frame = new Frame(WIDTH, HEIGHT);
		DrawManager.getInstance().setFrame(frame);
		int width = frame.getWidth();
		int height = frame.getHeight();

		recordsService = new RecordsService(new java.io.File(System.getProperty("user.home"),
				".space-invaders/profile.properties").toPath());
		registerRecordsShutdownHook(recordsService);
		if (recordsService.getSaveError() != null)
			LOGGER.warning(recordsService.getSaveError());
		if (recordsService.getLoadWarning() != null)
			LOGGER.warning(recordsService.getLoadWarning());
		endings = createEndingCollection(recordsService, new EndingBgm());

		GameState gameState;
		ShipType selectedShip = ShipType.STANDARD;
		int playerCount = 1;
		CustomLevelMenu customLevels = new CustomLevelMenu(Core::createCustomLevelSession,
				new SwingCustomLevelView(frame, FPS));

		int returnCode = 1;
		do {
			gameState = new GameState(1, 0, MAX_LIVES, 0, 0);
			// When starting a new game, reset the difficulty adjustment conditions (player has 1 life or less && player has not cleared 3 levels while on low difficulty)
			DifficultyAdjustWhilePlaying.getInstance().reset();
			switch (returnCode) {
			case 1:
				// Main menu.
				currentScreen = new TitleScreen(width, height, FPS);
				LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
						+ " title screen at " + FPS + " fps.");
				returnCode = frame.setScreen(currentScreen);
				LOGGER.info("Closing title screen.");

				if (returnCode == 2)
					returnCode = 14;
				break;
			case 14:
				currentScreen = new GameModeScreen(width, height, FPS);
				LOGGER.info("Starting game mode selection screen.");
				returnCode = frame.setScreen(currentScreen);
				playerCount = ((GameModeScreen) currentScreen).getPlayerCount();
				LOGGER.info("Closing game mode selection screen.");
				break;
			case 16:
				customLevels.run();
				returnCode = 14;
				break;
            case GameModeScreen.START_TIME_ATTACK:
                returnCode = playTimeAttack(width, height);
                break;
			case 2:
				// The selected ship decides how many lives the run starts with.
				LOGGER.info("Selected ship: " + selectedShip.getName());

					// Campaign lives belong to the run; in 2P, start at one and cap at two.
					int campaignMaxLives = playerCount == 2 ? 2
							: selectedShip.getMaxLives();
					int startingLives = playerCount == 2 ? 1 : campaignMaxLives;
					gameState = new GameState(1, 0, startingLives,
							0, 0);
					// Game & score.
					RunSession runSession = new RunSession(UUID.randomUUID().toString(),
							playerCount == 2 ? RunMode.CAMPAIGN_2P
									: RunMode.CAMPAIGN);
					recordsService.startRun(runSession.getRunId(),
							runSession.getMode());
					do {
						// Award one team life at the usual milestones, up to this mode's cap.
						boolean bonusLife = gameState.getLevel()
								% EXTRA_LIFE_FRECUENCY == 0
								&& gameState.getLivesRemaining() < campaignMaxLives;

						currentScreen = new GameScreen(gameState,
								applyDifficulty(CampaignStageData
										.getStageSettings(gameState.getLevel())),
								bonusLife, width, height, FPS, selectedShip,
								runSession, playerCount);
						LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
								+ " game screen at " + FPS + " fps.");
						frame.setScreen(currentScreen);
						LOGGER.info("Closing game screen.");

						boolean stageCleared = ((GameScreen) currentScreen).isStageCleared();
						gameState = ((GameScreen) currentScreen).getGameState();

						if (!stageCleared) {
							LOGGER.info("Stage " + gameState.getLevel()
									+ " failed. Not advancing.");
							break;
						}

						CampaignManager.updateMaxCampaignStage(
								Math.min(gameState.getLevel() + 1,
										CampaignStageData.getTotalStages()));
						LOGGER.info("Highest Stage is: " + CampaignManager.getMaxCampaignStage());

						gameState = new GameState(gameState.getLevel() + 1,
								gameState.getScore(),
								gameState.getLivesRemaining(),
								gameState.getBulletsShot(),
								gameState.getShipsDestroyed());

					} while (gameState.getLivesRemaining() > 0
							&& gameState.getLevel() <= CampaignStageData.getTotalStages());

					RunRecord completedRun = runSession.finish(gameState.getScore(),
							gameState.getShipsDestroyed(), System.currentTimeMillis());
					if (recordsService.completeRun(completedRun))
						LOGGER.info("Completed run recorded:\n" + RunRecordFormatter.format(completedRun));

					LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
							+ " score screen at " + FPS + " fps, with a score of "
							+ gameState.getScore() + ", "
							+ gameState.getLivesRemaining() + " lives remaining, "
							+ gameState.getBulletsShot() + " bullets shot and "
							+ gameState.getShipsDestroyed() + " ships destroyed.");
					currentScreen = new ScoreScreen(width, height, FPS, gameState,
							false, recordsService.getCurrentRunUnlocks(),
							runSession.getStats());
					returnCode = frame.setScreen(currentScreen);
					LOGGER.info("Closing score screen.");
					break;
				case 3:
					// High scores.
					currentScreen = new HighScoreScreen(width, height, FPS);
					LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
							+ " high score screen at " + FPS + " fps.");
					returnCode = frame.setScreen(currentScreen);
					LOGGER.info("Closing high score screen.");
					break;
				case 9:
					currentScreen = new PlayerRecordsScreen(width, height, FPS, recordsService);
					returnCode = frame.setScreen(currentScreen);
					break;
				case 4:
					currentScreen = new SettingsScreen(width, height, FPS);
					returnCode = frame.setScreen(currentScreen);
					break;
				case 5:
					currentScreen = new AudioControlScreen(width, height, FPS);
					returnCode = frame.setScreen(currentScreen);
					break;
				case 6:
					currentScreen = new ControlsSettingsScreen(width, height, FPS);
					returnCode = frame.setScreen(currentScreen);
					break;
				case 7:
					currentScreen = new ShipColorScreen(width, height, FPS);
					returnCode = frame.setScreen(currentScreen);
					break;
				case 8:
					// Infinite mode & score.
					RunSession infiniteSession = new RunSession(UUID.randomUUID().toString(),
							playerCount == 2 ? RunMode.INFINITE_2P
									: RunMode.INFINITE);
					recordsService.startRun(infiniteSession.getRunId(),
							infiniteSession.getMode());
					currentScreen = new InfiniteGameScreen(gameState, width, height,
							FPS, infiniteSession, playerCount);
					LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
							+ " infinite game screen at " + FPS + " fps.");
					frame.setScreen(currentScreen);
					LOGGER.info("Closing infinite game screen.");

					gameState = ((InfiniteGameScreen) currentScreen).getGameState();
					if (!((InfiniteGameScreen) currentScreen).isAbandoned()) {
						RunRecord infiniteRecord = infiniteSession.finish(gameState.getScore(),
								gameState.getShipsDestroyed(), System.currentTimeMillis());
						recordsService.completeRun(infiniteRecord);
					}

					LOGGER.info("Starting " + WIDTH + "x" + HEIGHT
							+ " score screen at " + FPS + " fps, with a score of "
							+ gameState.getScore() + ", "
							+ gameState.getBulletsShot() + " bullets shot and "
							+ gameState.getShipsDestroyed() + " ships destroyed.");
					// Infinite mode score screen, Space plays infinite mode again.
					currentScreen = new ScoreScreen(width, height, FPS, gameState,
							true, recordsService.getCurrentRunUnlocks(),
							infiniteSession.getStats());
					returnCode = frame.setScreen(currentScreen);
					LOGGER.info("Closing score screen.");
					break;
				case 15:
					// Story mode & score.
					returnCode = playStory(selectedShip, width, height,
							new DialogueStoryScenes(Core::showStoryOpening,
									new PlaceholderStoryScenes()));
					break;
			}

		} while (returnCode != 0);

		recordsService.close();
		if (recordsService.getSaveError() != null)
			LOGGER.warning(recordsService.getSaveError());
		fileHandler.flush();
		fileHandler.close();
		System.exit(0);
	}

	/** Shows the story opening narration and returns when the player is done. */
	private static void showStoryOpening() {
		currentScreen = new StoryNarrationScreen(frame.getWidth(),
				frame.getHeight(), FPS, StoryScript.openingNarration());
		frame.setScreen(currentScreen);
	}

    private static int playTimeAttack(final int width, final int height) {
        GameState state = new GameState(1, 0, ShipType.STANDARD.getMaxLives(), 0, 0);
        int cleared = 0;
        for (int stage = 1; stage <= TimeAttackResultScreen.STAGE_COUNT; stage++) {
            GameScreen screen = GameScreen.forTimeAttack(new GameState(stage,
                    state.getScore(), ShipType.STANDARD.getMaxLives(),
                    state.getBulletsShot(), state.getShipsDestroyed()),
                    applyDifficulty(CampaignStageData.getStageSettings(stage)), width, height, FPS);
            currentScreen = screen;
            frame.setScreen(screen);
            if (Thread.currentThread().isInterrupted()) return 0;
            state = screen.getGameState();
            if (!screen.isStageCleared()) break;
            cleared++;
        }
        currentScreen = new TimeAttackResultScreen(width, height, FPS, cleared, state.getScore());
        return frame.setScreen(currentScreen);
    }

	/**
	 * Plays story mode: the opening, the seven story stages with a question
	 * after stages 1 and 3, the ending and the score screen. Records work
	 * as in the campaign, but campaign progress is not saved.
	 *
	 * @param selectedShip
	 *            Ship picked by the player.
	 * @param width
	 *            Screen width.
	 * @param height
	 *            Screen height.
	 * @param scenes
	 *            Story scenes shown between the stages.
	 * @return Return code of the score screen.
	 */
	private static int playStory(final ShipType selectedShip, final int width,
			final int height, final StoryScenes scenes) {
		LOGGER.info("Starting story mode with " + selectedShip.getName() + ".");
		int maxLives = selectedShip.getMaxLives();
		GameState gameState = new GameState(1, 0, maxLives, 0, 0);
		StoryProgress progress = new StoryProgress();

		RunSession runSession = new RunSession(UUID.randomUUID().toString(),
				RunMode.STORY);
		recordsService.startRun(runSession.getRunId(), runSession.getMode());

		scenes.showOpening();
		while (gameState.getLivesRemaining() > 0
				&& gameState.getLevel() <= StoryProgress.TOTAL_STAGES) {
			int stage = gameState.getLevel();
			boolean bonusLife = stage % EXTRA_LIFE_FRECUENCY == 0
					&& gameState.getLivesRemaining() < maxLives;
			GameScreen screen = GameScreen.forStoryStage(gameState, progress,
					Core::applyStoryDifficulty, bonusLife, width, height, FPS,
					selectedShip, runSession);
			currentScreen = screen;
			// The route property fixes the answers for testing, so the
			// player is not asked on the screen in that case.
			screen.setStoryChoiceEnabled(System.getProperty(
					PlaceholderStoryScenes.ROUTE_PROPERTY) == null);
			LOGGER.info("Starting story stage " + stage + ".");
			frame.setScreen(screen);
			LOGGER.info("Closing story stage " + stage + ".");

			gameState = screen.getGameState();
			if (!screen.isStageCleared()) {
				LOGGER.info("Story stage " + stage + " failed.");
				break;
			}
			int chosen = screen.getStoryChoice();
			if (chosen >= 0)
				applyStoryChoice(stage, progress, chosen);
			else
				askStoryQuestion(stage, progress, scenes);
			gameState = new GameState(stage + 1, gameState.getScore(),
					gameState.getLivesRemaining(), gameState.getBulletsShot(),
					gameState.getShipsDestroyed());
		}

		if (gameState.getLevel() > StoryProgress.TOTAL_STAGES) {
			StoryRoute route = progress.getRoute();
			// Recorded before the scene, so the ending music plays during it
			// and the ending is kept even if the game is closed meanwhile.
			recordEnding(endings, route);
			scenes.showEnding(route);
		}

		RunRecord storyRecord = runSession.finish(gameState.getScore(),
				gameState.getShipsDestroyed(), System.currentTimeMillis());
		if (recordsService.completeRun(storyRecord))
			LOGGER.info("Completed story run recorded:\n"
					+ RunRecordFormatter.format(storyRecord));

		currentScreen = new ScoreScreen(width, height, FPS, gameState,
				false, recordsService.getCurrentRunUnlocks(),
				runSession.getStats());
		int returnCode = frame.setScreen(currentScreen);
		LOGGER.info("Closing score screen.");
		// The score screen's "play again" code is the campaign's; story mode
		// replays itself instead.
		return returnCode == 2 ? 15 : returnCode;
	}

	/**
	 * Applies the answer the player gave on the stage screen.
	 *
	 * @param stage
	 *            Stage that was just cleared.
	 * @param progress
	 *            Answers given so far.
	 * @param choice
	 *            0 or 1.
	 */
	static void applyStoryChoice(final int stage, final StoryProgress progress,
			final int choice) {
		if (stage == StoryProgress.FIRST_QUESTION_STAGE)
			progress.chooseFirst(choice);
		else if (stage == StoryProgress.MID_BOSS_STAGE)
			progress.chooseSecond(choice);
	}

	/**
	 * Asks the story question that follows a cleared stage: the first one
	 * after stage 1 and the second one after the stage 3 boss.
	 *
	 * @param stage
	 *            Stage that was just cleared.
	 * @param progress
	 *            Answers given so far.
	 * @param scenes
	 *            Story scenes that ask the questions.
	 */
	static void askStoryQuestion(final int stage, final StoryProgress progress,
			final StoryScenes scenes) {
		if (stage == StoryProgress.FIRST_QUESTION_STAGE)
			progress.chooseFirst(scenes.askFirst());
		else if (stage == StoryProgress.MID_BOSS_STAGE)
			progress.chooseSecond(scenes.askSecond(progress.getFirstChoice()));
	}

	/**
	 * Creates the collection of seen story endings and connects it to the
	 * records: the endings saved in the profile are restored, and each ending
	 * seen from now on is saved, plays its music and counts towards the
	 * Every Ending achievement.
	 *
	 * @param records
	 *            Records service that saves the seen endings.
	 * @param music
	 *            Plays the music of each ending that is seen.
	 * @return The connected ending collection.
	 */
	static EndingCollection createEndingCollection(final RecordsService records,
			final GameplayEventListener<EndingReachedEvent> music) {
		if (records == null || music == null)
			throw new IllegalArgumentException(
					"records and music must not be null.");
		GameplayEventPublisher events = new GameplayEventPublisher();
		EndingCollection collection = new EndingCollection(events);
		collection.restore(records.getSeenEndings());
		events.subscribe(EndingReachedEvent.class,
				event -> records.endingSeen(event.getEnding()));
		events.subscribe(EndingReachedEvent.class, music);
		events.subscribe(AllEndingsSeenEvent.class,
				event -> records.allEndingsSeen());
		return collection;
	}

	/**
	 * Records the ending of a finished story route.
	 *
	 * @param collection
	 *            Collection of seen endings.
	 * @param route
	 *            Route the player finished.
	 * @return Whether this is the first time the ending was seen.
	 */
	static boolean recordEnding(final EndingCollection collection,
			final StoryRoute route) {
		if (collection == null || route == null)
			throw new IllegalArgumentException(
					"collection and route must not be null.");
		return collection.see(Ending.fromNumber(route.getEndingNumber()));
	}

	/**
	 * Runs one validated custom stage in the existing window and returns its result.
	 * Call on the game's screen-running thread after file selection/import completes.
	 * This path never enters the official campaign loop, unlocks stages, or submits
	 * a high score. The caller decides which menu/result screen to display next.
	 */
	public static GameState playCustomLevel(final LevelDefinition definition) {
		if (frame == null)
			throw new IllegalStateException("The game window must be initialized first");
		return runCustomLevel(definition, GameplayConfig.getMultiplier(),
				frame.getWidth(), frame.getHeight(), FPS, screen -> {
					currentScreen = screen;
					frame.setScreen(screen);
				});
	}

	/** Creates the menu/controller's persistent custom-level selection for this window. */
	public static CustomLevelSession createCustomLevelSession() {
		if (frame == null)
			throw new IllegalStateException("The game window must be initialized first");
		return new CustomLevelSession(frame.getWidth(), frame.getHeight());
	}

	// Runner is separated so handoff and unlock isolation can be checked headlessly.
	static GameState runCustomLevel(final LevelDefinition definition, final double multiplier,
			final int width, final int height, final int fps, final Consumer<GameScreen> runner) {
		Objects.requireNonNull(runner, "runner");
		GameScreen custom = GameScreen.forCustomLevel(
				new GameState(1, 0, MAX_LIVES, 0, 0), definition, multiplier, width, height, fps);
		runner.accept(custom);
		return custom.getGameState();
	}

	private static GameSettings applyDifficulty(
			final GameSettings stageSettings) {
		return applyDifficulty(stageSettings, GameplayConfig.getMultiplier());
	}

	/**
	 * Applies the story mode difficulty, which is easier than the other
	 * modes. Also used by the story debug launcher, so both play the same.
	 *
	 * @param stageSettings
	 *            Settings of the story stage.
	 * @return Settings with the story difficulty applied.
	 */
	static GameSettings applyStoryDifficulty(
			final GameSettings stageSettings) {
		return applyDifficulty(stageSettings,
				GameplayConfig.getStoryMultiplier());
	}

	// The calculation is accessible to tests in the engine package.
	static GameSettings applyDifficulty(
			final GameSettings stageSettings, final double multiplier) {
		int movementInterval = Math.max(1,
				(int) Math.round(stageSettings.getBaseSpeed() * multiplier));
		int shootingInterval = Math.max(250,
				(int) Math.round(
						stageSettings.getShootingFrecuency() * multiplier));

		return new GameSettings(stageSettings.getFormationWidth(),
				stageSettings.getFormationHeight(), movementInterval,
				shootingInterval, stageSettings.getInitialX(),
				stageSettings.getInitialY());
	}

	/**
	 * Constructor, not called.
	 */
	private Core() {

	}

	/**
	 * Controls access to the logger.
	 *
	 * @return Application logger.
	 */
	public static Logger getLogger() {
		return LOGGER;
	}

	/**
	 * Controls access to the drawing manager.
	 *
	 * @return Application draw manager.
	 */
	public static DrawManager getDrawManager() {
		return DrawManager.getInstance();
	}

	/**
	 * Controls access to the input manager.
	 *
	 * @return Application input manager.
	 */
	public static InputManager getInputManager() {
		return InputManager.getInstance();
	}

	/**
	 * Controls access to the file manager.
	 *
	 * @return Application file manager.
	 */
	public static FileManager getFileManager() {
		return FileManager.getInstance();
	}

	/**
	 * Controls creation of new cooldowns.
	 *
	 * @param milliseconds
	 *                     Duration of the cooldown.
	 * @return A new cooldown.
	 */
	public static Cooldown getCooldown(final int milliseconds) {
		return new Cooldown(milliseconds);
	}

	/**
	 * Controls creation of new cooldowns with variance.
	 *
	 * @param milliseconds
	 *                     Duration of the cooldown.
	 * @param variance
	 *                     Variation in the cooldown duration.
	 * @return A new cooldown with variance.
	 */
	public static Cooldown getVariableCooldown(final int milliseconds,
			final int variance) {
		return new Cooldown(milliseconds, variance);
	}

	public static RecordsService getRecordsService() {
		return recordsService;
	}

	private static void registerRecordsShutdownHook(final RecordsService service) {
		Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
			public void run() {
				service.close();
				if (service.getSaveError() != null)
					LOGGER.warning(service.getSaveError());
			}
		}, "records-profile-shutdown"));
	}
}
