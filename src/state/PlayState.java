package state;

import entity.Player;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;

public class PlayState extends GameState {
    public PlayState(GameStateManager gsm) {
        super(gsm);
    }

    @Override
    public void update() {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            player.update();
        }

        // Cập nhật quái vật (khi pause, hàm này không được gọi nên quái đứng yên)
        gsm.gp.updateMonsters();
    }

    @Override
    public void draw(Graphics2D g2) {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            player.draw(g2);
        }

        // Vẽ quái vật
        gsm.gp.drawMonsters(g2);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.changeState(new PauseState(gsm, this));
        }
    }

    @Override
    public void keyReleased(int k) {
    }
}