package entity;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A* tìm đường cho quái trên lưới pixel mịn (mỗi ô CELL pixel).
 *
 * - Chỉ tìm trong một CỬA SỔ quanh quái và Player nên rẻ, không quét cả map.
 * - Ô nào đi được hay không do {@link Walkable} quyết định (thực tế là
 *   GameMap.canStand với bán kính chân của quái), nên thùng, bia mộ, cột...
 *   được tính đúng và cửa đóng / prop vừa vỡ luôn mới nhất.
 * - Ô chỉ được kiểm tra khi A* chạm tới (lazy) nên rất ít lần gọi canStand.
 * - Không cắt góc chéo xuyên mép vật cản.
 * - Kết quả được làm thẳng (string pulling) nên quái đi đường thẳng ngắn nhất
 *   thay vì đi zigzag theo ô.
 *
 * Mọi thứ chạy trên một luồng (Swing EDT) nên chỉ cần một instance dùng chung.
 */
final class MonsterPathfinder {

    /** Hỏi map: vòng tròn tâm (x, y) bán kính r có đứng được không (pixel). */
    interface Walkable {
        boolean canStand(double x, double y, double r);
    }

    static final int CELL = 16;

    // Số ô mở rộng quanh hộp bao (quái + Player) để vòng qua vật cản lớn
    private static final int MARGIN = 24;

    // Giới hạn kích thước cửa sổ và số ô duyệt, tránh giật khung hình
    private static final int MAX_WINDOW_CELLS = 60_000;
    private static final int MAX_EXPANSIONS = 8_000;

    // Làm thẳng đường: nhìn trước tối đa bấy nhiêu điểm
    private static final int SMOOTH_LOOKAHEAD = 14;

    private static final int COST_STRAIGHT = 10;
    private static final int COST_DIAGONAL = 14;

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DY = {0, 0, 1, -1, 1, -1, 1, -1};

    // Trạng thái của một lần tìm (cửa sổ)
    private Walkable world;
    private double radius;
    private int originX, originY;   // góc trên-trái của cửa sổ (đơn vị ô)
    private int winW, winH;
    private byte[] walkCache;       // 0 = chưa biết, 1 = đi được, 2 = bị chắn

    /**
     * Tìm đường từ (sx, sy) tới (gx, gy), tọa độ là TÂM vòng chân của quái (pixel).
     *
     * @return danh sách điểm cần đi qua (pixel, đã làm thẳng), điểm cuối gần
     *         Player nhất; null nếu không có đường.
     */
    double[][] findPath(
            Walkable world, int mapWidthPx, int mapHeightPx,
            double sx, double sy, double gx, double gy, double radius) {

        this.world = world;
        this.radius = radius + 1;   // chừa 1px để không đi sát mép

        int mapCellsW = Math.max(1, mapWidthPx / CELL);
        int mapCellsH = Math.max(1, mapHeightPx / CELL);

        int startCx = clamp((int) Math.floor(sx / CELL), 0, mapCellsW - 1);
        int startCy = clamp((int) Math.floor(sy / CELL), 0, mapCellsH - 1);
        int goalCx = clamp((int) Math.floor(gx / CELL), 0, mapCellsW - 1);
        int goalCy = clamp((int) Math.floor(gy / CELL), 0, mapCellsH - 1);

        // Cửa sổ tìm kiếm = hộp bao của hai điểm, nới thêm MARGIN
        int minCx = Math.max(0, Math.min(startCx, goalCx) - MARGIN);
        int minCy = Math.max(0, Math.min(startCy, goalCy) - MARGIN);
        int maxCx = Math.min(mapCellsW - 1, Math.max(startCx, goalCx) + MARGIN);
        int maxCy = Math.min(mapCellsH - 1, Math.max(startCy, goalCy) + MARGIN);

        originX = minCx;
        originY = minCy;
        winW = maxCx - minCx + 1;
        winH = maxCy - minCy + 1;

        if ((long) winW * winH > MAX_WINDOW_CELLS) {
            return null;   // quá xa, để quái đi thẳng / né cục bộ
        }

        walkCache = new byte[winW * winH];

        int start = index(startCx, startCy);

        // Quái có thể đang đứng sát / hơi chạm vật cản: luôn coi ô xuất phát là đi được
        walkCache[start] = 1;

        // Ô đích bị chắn (Player đứng sát thùng): lấy ô trống gần nhất
        int goal = index(goalCx, goalCy);
        if (!walkable(goal)) {
            goal = nearestWalkable(goalCx, goalCy, 4);
            if (goal < 0) {
                return null;
            }
        }

        int[] cellPath = search(start, goal);
        if (cellPath == null) {
            return null;
        }

        return smooth(cellPath, sx, sy);
    }

    // ------------------------------------------------------------------
    // A*
    // ------------------------------------------------------------------

    private int[] search(int start, int goal) {

        int total = winW * winH;

        int[] gScore = new int[total];
        int[] parent = new int[total];
        boolean[] closed = new boolean[total];
        java.util.Arrays.fill(gScore, Integer.MAX_VALUE);
        java.util.Arrays.fill(parent, -1);

        int goalX = goal % winW, goalY = goal / winW;

        // Mã hóa (f, index) vào một long: f ở 32 bit cao, index ở 32 bit thấp
        PriorityQueue<Long> open = new PriorityQueue<>();

        gScore[start] = 0;
        open.add(encode(heuristic(start % winW, start / winW, goalX, goalY), start));

        int expansions = 0;

        while (!open.isEmpty()) {

            int current = (int) (open.poll() & 0xFFFFFFFFL);

            if (closed[current]) {
                continue;
            }
            closed[current] = true;

            if (current == goal) {
                return rebuild(parent, current);
            }

            if (++expansions > MAX_EXPANSIONS) {
                return null;
            }

            int cx = current % winW;
            int cy = current / winW;

            for (int d = 0; d < 8; d++) {

                int nx = cx + DX[d];
                int ny = cy + DY[d];

                if (nx < 0 || ny < 0 || nx >= winW || ny >= winH) {
                    continue;
                }

                int next = ny * winW + nx;

                if (closed[next] || !walkable(next)) {
                    continue;
                }

                // Đi chéo: cả hai ô kề phải trống, không cắt góc vật cản
                boolean diagonal = d >= 4;
                if (diagonal
                        && (!walkable(cy * winW + nx) || !walkable(ny * winW + cx))) {
                    continue;
                }

                int tentative = gScore[current]
                        + (diagonal ? COST_DIAGONAL : COST_STRAIGHT);

                if (tentative < gScore[next]) {
                    gScore[next] = tentative;
                    parent[next] = current;
                    open.add(encode(tentative + heuristic(nx, ny, goalX, goalY), next));
                }
            }
        }

        return null;   // hết đường: Player nằm trong vùng kín
    }

    private static long encode(int f, int index) {
        return ((long) f << 32) | (index & 0xFFFFFFFFL);
    }

    // Khoảng cách octile
    private static int heuristic(int x, int y, int gx, int gy) {
        int dx = Math.abs(x - gx);
        int dy = Math.abs(y - gy);
        return COST_STRAIGHT * (dx + dy)
                + (COST_DIAGONAL - 2 * COST_STRAIGHT) * Math.min(dx, dy);
    }

    private int[] rebuild(int[] parent, int end) {

        int length = 0;
        for (int n = end; n != -1; n = parent[n]) {
            length++;
        }

        int[] cells = new int[length];
        for (int n = end, i = length - 1; n != -1; n = parent[n], i--) {
            cells[i] = n;
        }

        return cells;
    }

    // ------------------------------------------------------------------
    // Làm thẳng đường (string pulling)
    // ------------------------------------------------------------------

    private double[][] smooth(int[] cells, double sx, double sy) {

        List<double[]> out = new ArrayList<>();

        double ax = sx, ay = sy;
        int i = 1;   // cells[0] là ô xuất phát

        while (i < cells.length) {

            int far = Math.min(cells.length - 1, i + SMOOTH_LOOKAHEAD);
            int pick = i;

            // Chọn điểm xa nhất mà đi thẳng từ mỏ neo tới đó không bị chắn
            for (int k = far; k > i; k--) {
                if (segmentClear(ax, ay, centerX(cells[k]), centerY(cells[k]))) {
                    pick = k;
                    break;
                }
            }

            ax = centerX(cells[pick]);
            ay = centerY(cells[pick]);
            out.add(new double[]{ax, ay});
            i = pick + 1;
        }

        if (out.isEmpty()) {
            // Đã đứng ngay trong ô đích
            out.add(new double[]{centerX(cells[cells.length - 1]),
                    centerY(cells[cells.length - 1])});
        }

        return out.toArray(new double[0][]);
    }

    private boolean segmentClear(double ax, double ay, double bx, double by) {

        double dx = bx - ax;
        double dy = by - ay;
        double dist = Math.hypot(dx, dy);
        int steps = Math.max(1, (int) Math.ceil(dist / (CELL / 2.0)));

        for (int s = 1; s <= steps; s++) {
            double t = s / (double) steps;
            if (!world.canStand(ax + dx * t, ay + dy * t, radius)) {
                return false;
            }
        }

        return true;
    }

    // ------------------------------------------------------------------
    // Tiện ích lưới
    // ------------------------------------------------------------------

    private int index(int cellX, int cellY) {
        return (cellY - originY) * winW + (cellX - originX);
    }

    private double centerX(int idx) {
        return (originX + idx % winW) * CELL + CELL / 2.0;
    }

    private double centerY(int idx) {
        return (originY + idx / winW) * CELL + CELL / 2.0;
    }

    // Ô có đi được không: hỏi map lần đầu rồi nhớ lại
    private boolean walkable(int idx) {

        byte cached = walkCache[idx];

        if (cached == 0) {
            boolean ok = world.canStand(centerX(idx), centerY(idx), radius);
            walkCache[idx] = (byte) (ok ? 1 : 2);
            return ok;
        }

        return cached == 1;
    }

    // Tìm ô trống gần ô (cx, cy) nhất, quét theo vòng
    private int nearestWalkable(int cellX, int cellY, int maxRing) {

        for (int ring = 1; ring <= maxRing; ring++) {

            int best = -1;
            double bestDist = Double.MAX_VALUE;

            for (int dy = -ring; dy <= ring; dy++) {
                for (int dx = -ring; dx <= ring; dx++) {

                    if (Math.max(Math.abs(dx), Math.abs(dy)) != ring) {
                        continue;
                    }

                    int nx = cellX + dx;
                    int ny = cellY + dy;

                    if (nx < originX || ny < originY
                            || nx >= originX + winW || ny >= originY + winH) {
                        continue;
                    }

                    int idx = index(nx, ny);

                    if (walkable(idx)) {
                        double d = dx * dx + dy * dy;
                        if (d < bestDist) {
                            bestDist = d;
                            best = idx;
                        }
                    }
                }
            }

            if (best >= 0) {
                return best;
            }
        }

        return -1;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}