package state.menu;

import Main.GamePanel;
import entity.MonsterCatalog;
import state.GameStateManager;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.List;

/** Direct two-column monster picker for test sessions. */
public final class MonsterSelectState extends MenuScreen {
    private final SettingsState settingsState;

    public MonsterSelectState(GameStateManager gsm, SettingsState settingsState) {
        super(gsm);
        this.settingsState = settingsState;
        List<String> names = MonsterCatalog.names();
        for (int i = 0; i < names.size(); i++) {
            final int monsterIndex = i;
            int column = i / 13;
            int row = i % 13;
            int x = 102 + column * 388;
            int y = 96 + row * 28;
            boolean selected = i == gsm.gp.getSelectedMonsterIndex();
            String label = (selected ? "✓  " : "    ") + names.get(i);
            addButton(x, y, 360, 25, label, selected,
                    () -> {
                        MonsterCatalog.select(monsterIndex, gsm.gp);
                        gsm.changeState(settingsState);
                    });
        }
        addButton(390, 470, 180, 34, "QUAY LẠI", false,
                () -> gsm.changeState(settingsState));
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        g2.setColor(new Color(3, 12, 21, 160));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        drawCard(g2, 70, 34, 820, 480);
        text(g2, "CHỌN QUÁI TEST", 102, 70, 22, GOLD, true);
        text(g2, "Chọn một loại để dùng trong lượt chơi tiếp theo.", 102, 88, 12, MUTED, false);
    }

    @Override
    public void keyPressed(int key) {
        if (key == KeyEvent.VK_ESCAPE) {
            gsm.changeState(settingsState);
        } else {
            super.keyPressed(key);
        }
    }
}
