package map;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * A low-resolution "art pixel" canvas. The map art is drawn here one art pixel at a time
 * (16 art pixels per tile) and scaled up with hard edges when drawn, which gives the chunky pixel look.
 */
final class Pix {
    final int w, h;
    final int[] px;
    final BufferedImage img;

    Pix(int w, int h, boolean opaque) {
        this.w = w;
        this.h = h;
        img = new BufferedImage(w, h, opaque ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    }

    /** Filled rectangle; colours with alpha are blended over what is already there. */
    void r(int x, int y, int ww, int hh, int c) {
        if (ww <= 0 || hh <= 0) {
            return;
        }
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(w, x + ww), y1 = Math.min(h, y + hh);
        int al = c >>> 24;
        if (al == 0 || x0 >= x1 || y0 >= y1) {
            return;
        }
        for (int yy = y0; yy < y1; yy++) {
            int row = yy * w;
            for (int xx = x0; xx < x1; xx++) {
                px[row + xx] = al == 255 ? c : blend(px[row + xx], c, al);
            }
        }
    }

    void p(int x, int y, int c) {
        r(x, y, 1, 1, c);
    }

    /**
     * A plain copy of an image. Images whose pixels were written directly cannot be cached on the graphics card,
     * so every finished sprite or tile chunk is copied once; the copy draws much faster.
     */
    static BufferedImage managed(BufferedImage src) {
        if (src == null) {
            return null;
        }
        BufferedImage o = new BufferedImage(src.getWidth(), src.getHeight(),
                src.getType() == BufferedImage.TYPE_INT_RGB ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = o.createGraphics();
        g.setComposite(java.awt.AlphaComposite.Src);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return o;
    }

    static int blend(int dst, int src, int al) {
        int ia = 255 - al;
        int r = (((src >> 16) & 255) * al + ((dst >> 16) & 255) * ia) / 255;
        int g = (((src >> 8) & 255) * al + ((dst >> 8) & 255) * ia) / 255;
        int b = ((src & 255) * al + (dst & 255) * ia) / 255;
        int da = dst >>> 24;
        int oa = Math.max(da, al);
        return (oa << 24) | (r << 16) | (g << 8) | b;
    }
}
