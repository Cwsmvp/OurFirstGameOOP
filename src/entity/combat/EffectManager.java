package entity.combat;

import java.awt.Color;
import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/** Small reusable pool for short-lived impact sparks and floating damage text. */
public final class EffectManager {
    private static final AlphaComposite[] ALPHA = new AlphaComposite[256];
    private static final Color PARTICLE_HIGHLIGHT = new Color(255, 255, 235);
    private static final Color DAMAGE_TEXT = new Color(255, 245, 180);

    static {
        for (int alpha = 0; alpha < ALPHA.length; alpha++) {
            ALPHA[alpha] = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha / 255f);
        }
    }

    private final List<Particle> particles = new ArrayList<>();
    private final List<FloatingText> texts = new ArrayList<>();
    private final List<Particle> pool = new ArrayList<>();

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
    public void damageNumber(double x, double y, double amount) { texts.add(new FloatingText(x, y, (int)Math.round(amount))); }
    public void update(double dt) {
        for (int i = particles.size()-1; i >= 0; i--) { Particle p=particles.get(i); p.life-=dt; p.x+=p.vx*dt; p.y+=p.vy*dt; if(p.life<=0){particles.remove(i);pool.add(p);} }
        for (int i = texts.size()-1; i >= 0; i--) { FloatingText t=texts.get(i); t.life-=dt;t.y-=24*dt;if(t.life<=0)texts.remove(i); }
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
        } finally {
            g.setComposite(previousComposite);
        }
    }

    public void drawWorldUi(Graphics2D g) {
        Composite previousComposite = g.getComposite();
        try {
            for (FloatingText t : texts) {
                int alpha = (int) (255 * Math.min(1, t.life / .25));
                g.setComposite(ALPHA[alpha]);
                g.setColor(DAMAGE_TEXT);
                g.drawString("-" + t.amount, (int) t.x, (int) t.y);
            }
        } finally {
            g.setComposite(previousComposite);
        }
    }
    private static final class Particle { double x,y,vx,vy,life; Color color; void reset(double x,double y,double vx,double vy,Color c){this.x=x;this.y=y;this.vx=vx;this.vy=vy;color=c;life=.38;} }
    private static final class FloatingText { double x,y,life=0.8; int amount; FloatingText(double x,double y,int amount){this.x=x;this.y=y;this.amount=amount;} }
}
