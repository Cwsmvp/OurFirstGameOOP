package map;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * A small HTML-canvas-style wrapper around Graphics2D, so the drawing code of the web
 * prototype can be ported line by line and look the same. Colours are CSS strings
 * ("#rrggbb" or "rgba(r,g,b,a)"), angles are radians, and the path model matches canvas.
 */
final class Cv {
    Graphics2D g;
    BufferedImage img;
    private Paint fill = Color.BLACK, stroke = Color.BLACK;
    double lineWidth = 1, globalAlpha = 1;
    String lineCap = "butt";
    boolean smooth = false;
    private Path2D.Double path = new Path2D.Double();
    private final ArrayDeque<Object[]> stack = new ArrayDeque<>();
    private Composite baseComp = AlphaComposite.SrcOver;

    Cv(BufferedImage img) { this.img = img; this.g = img.createGraphics(); hints(); }
    Cv(Graphics2D g) { this.g = g; hints(); }

    static BufferedImage mk(int w, int h) { return new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB); }

    private void hints() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    // ---- colours ----
    private static final Map<String, Color> CC = new HashMap<>();
    static Color col(String s) {
        Color c = CC.get(s);
        if (c != null) return c;
        String t = s.trim();
        if (t.startsWith("#")) {
            String h = t.substring(1);
            if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
            int v = (int) Long.parseLong(h.substring(0, 6), 16);
            int a = h.length() >= 8 ? Integer.parseInt(h.substring(6, 8), 16) : 255;
            c = new Color((v >> 16) & 255, (v >> 8) & 255, v & 255, a);
        } else if (t.startsWith("rgb")) {
            String in = t.substring(t.indexOf('(') + 1, t.lastIndexOf(')'));
            String[] p = in.split(",");
            int r = (int) Math.round(Double.parseDouble(p[0].trim())), gg = (int) Math.round(Double.parseDouble(p[1].trim())), b = (int) Math.round(Double.parseDouble(p[2].trim()));
            double a = p.length > 3 ? Double.parseDouble(p[3].trim()) : 1;
            c = new Color(cl(r), cl(gg), cl(b), cl((int) Math.round(a * 255)));
        } else c = Color.MAGENTA;
        if (CC.size() < 20000) CC.put(s, c);
        return c;
    }
    private static int cl(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    static String rgba(String hex, double a) {
        Color c = col(hex);
        return "rgba(" + c.getRed() + "," + c.getGreen() + "," + c.getBlue() + "," + Math.max(0, Math.min(1, a)) + ")";
    }

    void fillStyle(String s) { fill = col(s); }
    void fillStyle(Paint p) { fill = p; }
    void strokeStyle(String s) { stroke = col(s); }

    /** canvas createRadialGradient with the inner circle at the same centre (all the prototype uses). */
    static Paint radial(double x, double y, double r0, double r1, float[] stops, String[] cols) {
        if (r1 <= 0.0001) r1 = 0.0001;
        float[] f = new float[stops.length];
        Color[] c = new Color[cols.length];
        float s0 = (float) (r0 / r1);
        for (int i = 0; i < stops.length; i++) f[i] = Math.min(1f, s0 + (1 - s0) * stops[i]);
        for (int i = 1; i < f.length; i++) if (f[i] <= f[i - 1]) f[i] = Math.min(1f, f[i - 1] + 1e-4f);
        for (int i = 0; i < cols.length; i++) c[i] = col(cols[i]);
        if (f[0] > 0) { // canvas pads with the first colour inside r0
            float[] f2 = new float[f.length + 1]; Color[] c2 = new Color[c.length + 1];
            f2[0] = 0; c2[0] = c[0];
            System.arraycopy(f, 0, f2, 1, f.length); System.arraycopy(c, 0, c2, 1, c.length);
            if (f2[1] <= 0) f2[1] = 1e-4f;
            f = f2; c = c2;
        }
        return new RadialGradientPaint(new Point2D.Double(x, y), (float) r1, f, c, MultipleGradientPaint.CycleMethod.NO_CYCLE);
    }

    // ---- state ----
    void save() { stack.push(new Object[]{g.getTransform(), fill, stroke, lineWidth, globalAlpha, lineCap, baseComp, g.getClip()}); }
    void restore() {
        Object[] s = stack.poll();
        if (s == null) return;
        g.setTransform((AffineTransform) s[0]); fill = (Paint) s[1]; stroke = (Paint) s[2]; lineWidth = (Double) s[3];
        globalAlpha = (Double) s[4]; lineCap = (String) s[5]; baseComp = (Composite) s[6]; g.setClip((java.awt.Shape) s[7]);
    }
    void translate(double x, double y) { g.translate(x, y); }
    void rotate(double a) { g.rotate(a); }
    void scale(double x, double y) { g.scale(x, y); }
    void setTransform(double a, double b, double c, double d, double e, double f) { g.setTransform(new AffineTransform(a, b, c, d, e, f)); }
    AffineTransform getTransform() { return g.getTransform(); }
    void setTransform(AffineTransform t) { g.setTransform(t); }
    void composite(String op) {
        switch (op) {
            case "destination-out": baseComp = AlphaComposite.DstOut; break;
            case "lighter": baseComp = AlphaComposite.SrcOver; break;
            case "source-atop": baseComp = AlphaComposite.SrcAtop; break;
            case "destination-in": baseComp = AlphaComposite.DstIn; break;
            default: baseComp = AlphaComposite.SrcOver;
        }
    }
    private void comp() {
        float a = (float) Math.max(0, Math.min(1, globalAlpha));
        if (baseComp instanceof AlphaComposite) g.setComposite(((AlphaComposite) baseComp).derive(a));
        else g.setComposite(AlphaComposite.SrcOver.derive(a));
    }
    void smoothing(boolean on) {
        smooth = on;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    // ---- rects ----
    void fillRect(double x, double y, double w, double h) {
        if (w < 0) { x += w; w = -w; }
        if (h < 0) { y += h; h = -h; }
        comp(); g.setPaint(fill); g.fill(new Rectangle2D.Double(x, y, w, h));
    }
    void strokeRect(double x, double y, double w, double h) { comp(); g.setPaint(stroke); g.setStroke(st()); g.draw(new Rectangle2D.Double(x, y, w, h)); }
    void clearRect(double x, double y, double w, double h) {
        Composite c = g.getComposite(); g.setComposite(AlphaComposite.Clear); g.fill(new Rectangle2D.Double(x, y, w, h)); g.setComposite(c);
    }

    // ---- paths ----
    void beginPath() { path = new Path2D.Double(); }
    void moveTo(double x, double y) { path.moveTo(x, y); }
    void lineTo(double x, double y) { if (path.getCurrentPoint() == null) path.moveTo(x, y); else path.lineTo(x, y); }
    void quadraticCurveTo(double cx, double cy, double x, double y) { if (path.getCurrentPoint() == null) path.moveTo(cx, cy); path.quadTo(cx, cy, x, y); }
    void bezierCurveTo(double c1x, double c1y, double c2x, double c2y, double x, double y) { if (path.getCurrentPoint() == null) path.moveTo(c1x, c1y); path.curveTo(c1x, c1y, c2x, c2y, x, y); }
    void closePath() { if (path.getCurrentPoint() != null) path.closePath(); }
    void rect(double x, double y, double w, double h) { path.append(new Rectangle2D.Double(x, y, w, h), false); }
    void arc(double x, double y, double r, double a0, double a1) { arc(x, y, r, a0, a1, false); }
    void arc(double x, double y, double r, double a0, double a1, boolean ccw) { ellipse(x, y, r, r, 0, a0, a1, ccw); }
    void ellipse(double x, double y, double rx, double ry, double rot, double a0, double a1) { ellipse(x, y, rx, ry, rot, a0, a1, false); }
    void ellipse(double x, double y, double rx, double ry, double rot, double a0, double a1, boolean ccw) {
        if (rx < 0 || ry < 0) return;
        double sweep = ccw ? a0 - a1 : a1 - a0;
        boolean full = Math.abs(sweep) >= Math.PI * 2 - 1e-9;
        java.awt.Shape sh;
        if (full) sh = new Ellipse2D.Double(x - rx, y - ry, rx * 2, ry * 2);
        else {
            double tau = Math.PI * 2;
            double s = ((sweep % tau) + tau) % tau;
            double start = -Math.toDegrees(a0), ext = -Math.toDegrees(ccw ? -s : s);
            sh = new Arc2D.Double(x - rx, y - ry, rx * 2, ry * 2, start, ext, Arc2D.OPEN);
        }
        if (rot != 0) sh = AffineTransform.getRotateInstance(rot, x, y).createTransformedShape(sh);
        path.append(sh, !full && path.getCurrentPoint() != null);
    }
    void fill() { comp(); g.setPaint(fill); g.fill(path); }
    void stroke() { comp(); g.setPaint(stroke); g.setStroke(st()); g.draw(path); }
    void clip() { g.clip(path); }
    private float[] dash;
    void setLineDash(float[] d) { dash = d == null || d.length == 0 ? null : d; }
    private BasicStroke st() {
        int cap = "round".equals(lineCap) ? BasicStroke.CAP_ROUND : "square".equals(lineCap) ? BasicStroke.CAP_SQUARE : BasicStroke.CAP_BUTT;
        return dash == null ? new BasicStroke((float) lineWidth, cap, BasicStroke.JOIN_MITER, 10f)
                : new BasicStroke((float) lineWidth, cap, BasicStroke.JOIN_MITER, 10f, dash, 0f);
    }

    // ---- images ----
    void drawImage(BufferedImage im, double x, double y) { drawImage(im, x, y, im.getWidth(), im.getHeight()); }
    void drawImage(BufferedImage im, double x, double y, double w, double h) {
        comp();
        AffineTransform t = new AffineTransform();
        t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
        g.drawImage(im, t, null);
    }

    void dispose() { g.dispose(); }
}
