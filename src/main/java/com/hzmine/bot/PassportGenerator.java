package com.hzmine.bot;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

public class PassportGenerator {

    // ==== Координаты под макет 1024x736 ====
    // Большой квадрат (скин)
    private static final int SKIN_X = 28,  SKIN_Y = 28,  SKIN_W = 319, SKIN_H = 389;

    // Маленькие квадраты снизу
    private static final int TG_X = 38,   TG_Y = 585,   TG_W = 129,   TG_H = 129;
    private static final int PLUS_X = 213, PLUS_Y = 585, PLUS_W = 129, PLUS_H = 129;

    // Три строки справа (координата Y — это нижняя граница строки/линия, текст рисуем чуть выше)
    private static final int LINE1_X = 405, LINE1_BASELINE_Y = 102;
    private static final int LINE2_X = 405, LINE2_BASELINE_Y = 217;
    private static final int LINE3_X = 405, LINE3_BASELINE_Y = 327;

    private static final Color TEXT_COLOR = new Color(43, 36, 28);
    private static final Color PIN_BG_COLOR = new Color(138, 107, 72, 180);

    private final File imagesFolder;

    public PassportGenerator(File imagesFolder) {
        this.imagesFolder = imagesFolder;
    }

    public File generate(String nick, String uuid, PinsReader.PinData pins,
                         long linkedAt, BufferedImage telegramAvatar) throws Exception {
        File bgFile = new File(imagesFolder, "passport.png");
        if (!bgFile.exists()) throw new IllegalStateException("passport.png не найден в " + imagesFolder);

        BufferedImage bg = ImageIO.read(bgFile);
        Graphics2D g = bg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        // 1. Скин (2D-бюст) в большом квадрате
        try {
            BufferedImage skin = downloadSkinBust(nick);
            drawImageCover(g, skin, SKIN_X, SKIN_Y, SKIN_W, SKIN_H);
        } catch (Exception e) {
            System.out.println("!!! Не удалось загрузить скин для " + nick + ": " + e);
        }

        // 2. Аватар Telegram в левом маленьком квадрате
        if (telegramAvatar != null) {
            drawImageCover(g, telegramAvatar, TG_X, TG_Y, TG_W, TG_H);
        }

        // 3. Пин HZMINE+ в правом маленьком квадрате (только если разблокирован)
        boolean hasPlus = pins != null && pins.unlocked != null && pins.unlocked.contains("hzmine_plus");
        if (hasPlus) {
            drawHzminePlusBadge(g, PLUS_X, PLUS_Y, PLUS_W, PLUS_H);
        }

        // 4. Строка 1: слева закреплённый пин, правее ник
        String currentPin = (pins == null || pins.current == null || pins.current.isBlank() || pins.current.equals("—"))
                ? "нет" : pins.current;

        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        FontMetrics fmPin = g.getFontMetrics();
        String pinText = "[" + currentPin + "]";
        int pinWidth = fmPin.stringWidth(pinText);

        // Плашка под пин
        g.setColor(PIN_BG_COLOR);
        int padX = 12, padY = 6;
        g.fill(new RoundRectangle2D.Float(
                LINE1_X - padX,
                LINE1_BASELINE_Y - fmPin.getAscent() - padY + 4,
                pinWidth + padX * 2,
                fmPin.getHeight() + padY * 2 - 4,
                14, 14
        ));

        g.setColor(TEXT_COLOR);
        g.drawString(pinText, LINE1_X, LINE1_BASELINE_Y);

        // Никнейм правее пина
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString(nick, LINE1_X + pinWidth + 22, LINE1_BASELINE_Y + 2);

        // 5. Строка 2: первые 8 символов UUID
        String shortUuid = (uuid != null && uuid.length() >= 8) ? uuid.substring(0, 8) : String.valueOf(uuid);
        g.setFont(new Font("SansSerif", Font.PLAIN, 28));
        g.drawString("UUID: " + shortUuid, LINE2_X, LINE2_BASELINE_Y);

        // 6. Строка 3: дата привязки
        g.setFont(new Font("SansSerif", Font.PLAIN, 28));
        g.drawString("Привязан: " + formatDate(linkedAt), LINE3_X, LINE3_BASELINE_Y);

        g.dispose();

        File out = File.createTempFile("passport-", ".png");
        ImageIO.write(bg, "png", out);
        return out;
    }

    private void drawImageCover(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        if (img == null) return;
        Shape oldClip = g.getClip();
        g.setClip(x, y, w, h);

        double imgRatio = (double) img.getWidth() / img.getHeight();
        double boxRatio = (double) w / h;

        int drawW, drawH, drawX, drawY;
        if (imgRatio > boxRatio) {
            drawH = h;
            drawW = (int) (h * imgRatio);
            drawX = x - (drawW - w) / 2;
            drawY = y;
        } else {
            drawW = w;
            drawH = (int) (w / imgRatio);
            drawX = x;
            drawY = y - (drawH - h) / 2;
        }
        g.drawImage(img, drawX, drawY, drawW, drawH, null);
        g.setClip(oldClip);
    }

    private void drawHzminePlusBadge(Graphics2D g, int x, int y, int w, int h) {
        // Если есть готовая картинка значка — используем её
        File icon = new File(imagesFolder, "hzmine_plus.png");
        if (icon.exists()) {
            try {
                BufferedImage img = ImageIO.read(icon);
                drawImageCover(g, img, x, y, w, h);
                return;
            } catch (Exception ignored) {}
        }

        // Иначе рисуем аккуратный бейдж
        GradientPaint gp = new GradientPaint(x, y, new Color(255, 215, 100),
                x + w, y + h, new Color(180, 120, 255));
        g.setPaint(gp);
        g.fill(new RoundRectangle2D.Float(x + 10, y + 22, w - 20, h - 44, 18, 18));

        g.setColor(new Color(43, 36, 28));
        g.setFont(new Font("SansSerif", Font.BOLD, 20));
        FontMetrics fm = g.getFontMetrics();
        String t1 = "HZMINE+";
        int tx = x + (w - fm.stringWidth(t1)) / 2;
        g.drawString(t1, tx, y + h / 2 + fm.getAscent() / 2 - 2);

        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        FontMetrics fm2 = g.getFontMetrics();
        String t2 = "активен";
        int tx2 = x + (w - fm2.stringWidth(t2)) / 2;
        g.drawString(t2, tx2, y + h / 2 + fm.getAscent() / 2 + 18);
    }

    private BufferedImage downloadSkinBust(String nick) throws Exception {
        URL url = new URL("https://mc-heads.net/body/" + nick + "/left");
        return ImageIO.read(url);
    }

    private String formatDate(long millis) {
        if (millis <= 0) return "—";
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy");
        sdf.setTimeZone(TimeZone.getTimeZone("Europe/Moscow"));
        return sdf.format(new Date(millis));
    }
}
