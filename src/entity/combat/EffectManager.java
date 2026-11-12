package entity.combat;

import java.awt.Color;
import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.List;

/** Small reusable pool for short-lived impact sparks and floating damage text. */
public final class EffectManager {
    private static final AlphaComposite[] ALPHA = new AlphaComposite[256];
    private static final Color PARTICLE_HIGHLIGHT = new Color(255, 255, 235);
    private static final double DAMAGE_MERGE_TIMEOUT = .8;
    private static final BufferedImage HIT_SHEET = loadHitSheet();
    private static final BufferedImage GOLD_HIT_SHEET = loadGoldHitSheet();
    private static final BufferedImage SAKURA_HIT_SHEET = loadSakuraHitSheet();

    static {
        for (int alpha = 0; alpha < ALPHA.length; alpha++) {
            ALPHA[alpha] = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha / 255f);
        }
    }

    private final List<Particle> particles = new ArrayList<>();
    private final List<FloatingText> texts = new ArrayList<>();
    private final List<HitImpact> hitImpacts = new ArrayList<>();
    private final List<Particle> pool = new ArrayList<>();
    private int nextHitSprite;

    public void burst(double x, double y, int count, Color color) {
        burstPalette(x,y,count,color);
    }
    public void burstPalette(double x,double y,int count,Color... palette){
        if(palette.length==0)return;
        for (int i = 0; i < count; i++) {
            Particle p = pool.isEmpty() ? new Particle() : pool.remove(pool.size() - 1);
            double angle = Math.PI * 2 * i / Math.max(1, count) + (i%2)*.12;
            p.reset(x, y, Math.cos(angle) * (35 + i % 3 * 14), Math.sin(angle) * (35 + i % 3 * 14), palette[i%palette.length]);
            particles.add(p);
        }
    }
    public void damageNumber(double x, double y, double amount) {
        damageNumber(null, x, y, amount);
    }

    public void damageNumber(Object target, double x, double y, double amount) {
        int roundedDamage = Math.max(0, (int) Math.round(amount));
        if (roundedDamage == 0) return;
        if (target != null) {
            for (int i = texts.size() - 1; i >= 0; i--) {
                FloatingText text = texts.get(i);
                if (text.target == target && text.life > 0) {
                    text.amount = Math.min(Integer.MAX_VALUE - roundedDamage, text.amount) + roundedDamage;
                    text.x = x;
                    text.life = DAMAGE_MERGE_TIMEOUT;
                    return;
                }
            }
        }
        texts.add(new FloatingText(target, x, y, roundedDamage));
    }

    public void hitSprite(double x, double y, double radius) {
        hitSprite(x, y, radius, false);
    }

    public void hitSprite(double x, double y, double radius, boolean golden) {
        addHitSprite(golden ? GOLD_HIT_SHEET : HIT_SHEET, x, y, radius);
    }

    public void sakuraHitSprite(double x, double y, double radius) {
        addHitSprite(SAKURA_HIT_SHEET, x, y, radius);
    }

    private void addHitSprite(BufferedImage requestedSheet, double x, double y, double radius) {
        BufferedImage sheet = requestedSheet != null ? requestedSheet : HIT_SHEET;
        if (sheet == null) return;
        int cellWidth = sheet.getWidth() / 4;
        int cellHeight = sheet.getHeight() / 3;
        int width = Math.max(48, (int) Math.round(radius * 2.8));
        int height = Math.max(24, (int) Math.round(width * cellHeight / (double) cellWidth));
        hitImpacts.add(new HitImpact(sheet, x, y, nextHitSprite++ % 12, width, height));
    }
    public void update(double dt) {
        for (int i = particles.size()-1; i >= 0; i--) { Particle p=particles.get(i); p.life-=dt; p.x+=p.vx*dt; p.y+=p.vy*dt; if(p.life<=0){particles.remove(i);pool.add(p);} }
        for (int i = texts.size()-1; i >= 0; i--) { FloatingText t=texts.get(i); t.life-=dt;t.y-=24*dt;if(t.life<=0)texts.remove(i); }
        for (int i = hitImpacts.size() - 1; i >= 0; i--) {
            HitImpact impact = hitImpacts.get(i);
            impact.life -= dt;
            if (impact.life <= 0) hitImpacts.remove(i);
        }
    }
    public void draw(Graphics2D g) {
        drawAirEffects(g);
        drawWorldUi(g);
    }

    public void drawAirEffects(Graphics2D g) {
        Composite previousComposite = g.getComposite();
        try {
            for (Particle p : particles) {
                int alpha = (int) (235 * Math.min(1, p.life / .12));
                int size = 2 + (int) (2 * Math.min(1, p.life / .2));
                g.setComposite(ALPHA[alpha]);
                g.setColor(p.color);
                g.fillRect((int) p.x, (int) p.y, size, size);
                if (p.life > .12) {
                    g.setComposite(ALPHA[alpha / 2]);
                    g.setColor(PARTICLE_HIGHLIGHT);
                    g.drawLine((int) p.x - size, (int) p.y, (int) p.x + size, (int) p.y);
                    g.drawLine((int) p.x, (int) p.y - size, (int) p.x, (int) p.y + size);
                }
            }
            drawHitImpacts(g);
        } finally {
            g.setComposite(previousComposite);
        }
    }

    private void drawHitImpacts(Graphics2D g) {
        if (HIT_SHEET == null) return;
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            for (HitImpact impact : hitImpacts) {
                int cellWidth = impact.sheet.getWidth() / 4;
                int cellHeight = impact.sheet.getHeight() / 3;
                float fade = (float) Math.max(0, Math.min(1, impact.life / impact.maxLife));
                g.setComposite(ALPHA[Math.min(255, Math.round(230 * fade))]);
                int sourceX = (impact.sprite % 4) * cellWidth;
                int sourceY = (impact.sprite / 4) * cellHeight;
                int left = (int) Math.round(impact.x - impact.width / 2.0);
                int top = (int) Math.round(impact.y - impact.height / 2.0);
                g.drawImage(impact.sheet, left, top, left + impact.width, top + impact.height,
                        sourceX, sourceY, sourceX + cellWidth, sourceY + cellHeight, null);
            }
        } finally {
            g.setRenderingHints(oldHints);
        }
    }

    public void drawWorldUi(Graphics2D g) {
        Composite previousComposite = g.getComposite();
        Color previousColor = g.getColor();
        java.awt.Font previousFont = g.getFont();
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                    RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            for (FloatingText t : texts) {
                int alpha = (int) (255 * Math.min(1, t.life / .25));
                double intensity = Math.min(1, Math.log1p(t.amount / 10.0) / Math.log1p(1000.0 / 10.0));
                int fontSize = (int) Math.round(Math.min(38, 13 + 22 * intensity));
                String label = "-" + t.amount;
                int x = (int) Math.round(t.x);
                int y = (int) Math.round(t.y);
                g.setComposite(ALPHA[alpha]);
                g.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.BOLD, fontSize));

                // Use a chunky pixel edge so the number stays legible over combat effects.
                g.setColor(Color.BLACK);
                for (int offsetY = -2; offsetY <= 2; offsetY++) {
                    for (int offsetX = -2; offsetX <= 2; offsetX++) {
                        if (offsetX != 0 || offsetY != 0) g.drawString(label, x + offsetX, y + offsetY);
                    }
                }
                g.setColor(new Color(255, (int) Math.round(38 - 18 * intensity),
                        (int) Math.round(48 - 28 * intensity)));
                g.drawString(label, x, y);
            }
        } finally {
            g.setComposite(previousComposite);
            g.setColor(previousColor);
            g.setFont(previousFont);
            g.setRenderingHints(oldHints);
        }
    }
    private static final class Particle { double x,y,vx,vy,life; Color color; void reset(double x,double y,double vx,double vy,Color c){this.x=x;this.y=y;this.vx=vx;this.vy=vy;color=c;life=.38;} }
    private static final class FloatingText {
        final Object target;
        double x,y,life=DAMAGE_MERGE_TIMEOUT;
        int amount;
        FloatingText(Object target,double x,double y,int amount){this.target=target;this.x=x;this.y=y;this.amount=amount;}
    }
    private static final class HitImpact {
        final BufferedImage sheet;
        final double x, y, maxLife = .16;
        final int sprite, width, height;
        double life = maxLife;
        HitImpact(BufferedImage sheet, double x, double y, int sprite, int width, int height) {
            this.sheet = sheet; this.x = x; this.y = y; this.sprite = sprite; this.width = width; this.height = height;
        }
    }

    private static BufferedImage loadHitSheet() {
        try (var stream = EffectManager.class.getResourceAsStream("/Effects/hit-impact-sheet.png")) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", "Effects", "hit-impact-sheet.png");
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Hit sprite sheet unavailable: " + ex.getMessage());
        }
        return null;
    }

    private static BufferedImage loadGoldHitSheet() {
        try (var stream = EffectManager.class.getResourceAsStream("/Effects/golden-cloud-slash-sheet.png")) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", "Effects", "golden-cloud-slash-sheet.png");
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Golden hit sprite sheet unavailable: " + ex.getMessage());
        }
        return null;
    }

    private static BufferedImage loadSakuraHitSheet() {
        try (var stream = EffectManager.class.getResourceAsStream("/Effects/sakura-katana-hit-sheet.png")) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", "Effects", "sakura-katana-hit-sheet.png");
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Sakura hit sprite sheet unavailable: " + ex.getMessage());
        }
        return null;
    }
}
