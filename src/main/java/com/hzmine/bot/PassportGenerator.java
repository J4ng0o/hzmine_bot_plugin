private void drawPinContain(Graphics2D g, String pinName, int x, int y, int w, int h) {
    if (pinName == null || pinName.isBlank()) return;

    File f = new File(imagesFolder, pinName + ".png");
    if (!f.exists() && pinName.equals("check")) {
        f = new File(imagesFolder, "hzmine_plus.png");
    }

    if (f.exists()) {
        try {
            BufferedImage img = ImageIO.read(f);
            img = trimTransparent(img);

            // центрируем по квадрату (не прижимаем к низу)
            double imgRatio = (double) img.getWidth() / img.getHeight();
            double boxRatio = (double) w / h;

            int drawW, drawH;
            if (imgRatio > boxRatio) {
                drawW = w;
                drawH = (int) (w / imgRatio);
            } else {
                drawH = h;
                drawW = (int) (h * imgRatio);
            }

            int drawX = x + (w - drawW) / 2;
            int drawY = y + (h - drawH) / 2;

            g.drawImage(img, drawX, drawY, drawW, drawH, null);
            return;
        } catch (Exception e) {
            System.out.println("!!! Не удалось прочитать пин " + f.getName() + ": " + e);
        }
    }

    drawTextBadge(g, pinName, x, y, w, h);
}
