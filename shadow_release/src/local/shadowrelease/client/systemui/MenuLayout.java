package local.shadowrelease.client.systemui;

public record MenuLayout(Rect frame, Rect heading, Rect body, Rect footer, Rect navigation) {
    public static MenuLayout of(int width, int height, boolean status) {
        int panelWidth = status ? 96 + height * 11 / 20
                                : Math.min(width - 12, 168 + height * 10 / 9);
        panelWidth = Math.min(width - Math.min(12, width / 12), Math.min(status ? 390 : 760, panelWidth));
        int panelHeight = Math.min(430, height - Math.min(14, height / 14));
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;
        int pad = Math.min(!status && width <= 329 ? 7 : 10, panelWidth / 16);
        int headingWidth = Math.min(panelWidth - 2 * pad, status ? panelWidth * 11 / 20 : 320);
        int headingHeight = panelHeight >= 290 ? 28 : 20;
        int bodyY = y + headingHeight + 20;
        int navY = y + panelHeight - 22;
        int footerY = navY - 16;
        return new MenuLayout(new Rect(x, y, panelWidth, panelHeight),
            new Rect((width - headingWidth) / 2, y + 9, headingWidth, headingHeight),
            new Rect(x + pad, bodyY, panelWidth - 2 * pad, Math.max(0, footerY - bodyY - 3)),
            new Rect(x + pad, footerY, panelWidth - 2 * pad, 16),
            new Rect(x + pad, navY, panelWidth - 2 * pad, 15));
    }

    public static StatusRows statusRows(Rect body, int rows) {
        int detailHeight = Math.clamp(body.height() / 5, 23, 80);
        int room = Math.max(0, body.height() - 85 - detailHeight);
        int rowHeight = Math.clamp(room / 5, 11, 23);
        int count = Math.min(rows, room / rowHeight);
        Rect list = new Rect(body.x(), body.y() + 82, body.width(), count * rowHeight);
        int detailY = list.bottom() + 3;
        return new StatusRows(list, new Rect(body.x(), detailY, body.width(), Math.max(0, body.bottom() - detailY)), rowHeight, count);
    }

    public record StatusRows(Rect list, Rect detail, int rowHeight, int count) {}

    public static int armyListWidth(int contentWidth) {
        return Math.max(122, contentWidth - 145);
    }

    public static int armyLevelX(int contentWidth) {
        return Math.clamp(armyListWidth(contentWidth) / 2, 90, 260);
    }

    public record Rect(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }
        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }
}
