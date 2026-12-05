package screen;

import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

import audio.AudioManager;
import engine.ControlsConfig;
import engine.InputManager;
import entity.Bullet;
import entity.Ship;

/** Shared movement and primary-fire rules for campaign and infinite runs. */
final class PlayerShipControls {
	private final InputManager input;
	private final List<PlayerSlot> players;
	private final Set<Bullet> bullets;
	private final int screenWidth;
	private final IntConsumer shotsFired;

	PlayerShipControls(final InputManager input,
			final List<PlayerSlot> players, final Set<Bullet> bullets,
			final int screenWidth, final IntConsumer shotsFired) {
		this.input = input;
		this.players = players;
		this.bullets = bullets;
		this.screenWidth = screenWidth;
		this.shotsFired = shotsFired;
	}

	void updatePrimaryPlayer() {
		updatePlayer(this.players.get(0));
	}

	void updateSecondaryPlayers() {
		for (int index = 1; index < this.players.size(); index++)
			updatePlayer(this.players.get(index));
	}

	void updatePlayer(final PlayerSlot player) {
		Ship ship = player.getShip();
		if (!player.isAlive() || ship.isDestroyed())
			return;

		boolean moveLeft = this.input.isKeyDown(
				player.getKey(ControlsConfig.LEFT));
		boolean moveRight = this.input.isKeyDown(
				player.getKey(ControlsConfig.RIGHT));
		boolean canMoveRight = ship.getPositionX() + ship.getWidth()
				+ ship.getSpeed() <= this.screenWidth - 1;
		boolean canMoveLeft = ship.getPositionX() - ship.getSpeed() >= 1;
		if (moveRight && canMoveRight)
			ship.moveRight();
		if (moveLeft && canMoveLeft)
			ship.moveLeft();

		if (this.input.isKeyDown(player.getKey(ControlsConfig.FIRE))) {
			int fired = ship.shoot(this.bullets);
			this.shotsFired.accept(fired);
			if (fired > 0)
				AudioManager.playSFX("audio/sfx/player_shoot.wav");
		}
	}
}
