package map;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** Fixed 4x bilinear enlargement of a premultiplied lightmap, followed by a 1:1 screen blit. */
final class LightmapScaler {
    private BufferedImage image;
    private int[] left, right, weights, topRow, bottomRow;
    private int sourceWidth = -1;

    BufferedImage scale(BufferedImage source, int width, int height) {
        if (image == null || image.getWidth() != width || image.getHeight() != height) {
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
            left = new int[width];
            right = new int[width];
            weights = new int[width];
            topRow = new int[width];
            bottomRow = new int[width];
            sourceWidth = -1;
        }
        int sourceHeight = source.getHeight();
        if (sourceWidth != source.getWidth()) {
            sourceWidth = source.getWidth();
            for (int x = 0; x < width; x++) {
                int position = x * 2 - 3;
                int index = Math.floorDiv(position, 8);
                left[x] = Math.max(0, Math.min(sourceWidth - 1, index));
                right[x] = Math.max(0, Math.min(sourceWidth - 1, index + 1));
                weights[x] = Math.floorMod(position, 8) * 32;
            }
        }
        int[] input = ((DataBufferInt) source.getRaster().getDataBuffer()).getData();
        int[] output = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        int cachedTop = -1, cachedBottom = -1;
        for (int y = 0; y < height; y++) {
            int position = y * 2 - 3, index = Math.floorDiv(position, 8);
            int top = Math.max(0, Math.min(sourceHeight - 1, index));
            int bottom = Math.max(0, Math.min(sourceHeight - 1, index + 1));
            if (top != cachedTop) {
                if (top == cachedBottom) {
                    int[] previous = topRow;
                    topRow = bottomRow;
                    bottomRow = previous;
                } else {
                    horizontal(input, top * sourceWidth, topRow);
                }
                cachedTop = top;
                cachedBottom = -1;
            }
            if (bottom != cachedBottom) {
                horizontal(input, bottom * sourceWidth, bottomRow);
                cachedBottom = bottom;
            }
            int weight = Math.floorMod(position, 8) * 32, offset = y * width;
            for (int x = 0; x < width; x++) output[offset + x] = blend(topRow[x], bottomRow[x], weight);
        }
        return image;
    }

    private void horizontal(int[] input, int offset, int[] row) {
        for (int x = 0; x < row.length; x++) {
            row[x] = blend(input[offset + left[x]], input[offset + right[x]], weights[x]);
        }
    }

    private static int blend(int a, int b, int weight) {
        int inverse = 256 - weight;
        int rb = (((a & 0x00FF00FF) * inverse + (b & 0x00FF00FF) * weight) >>> 8) & 0x00FF00FF;
        int ag = ((((a >>> 8) & 0x00FF00FF) * inverse + ((b >>> 8) & 0x00FF00FF) * weight) >>> 8) & 0x00FF00FF;
        return rb | (ag << 8);
    }
}
