package com.hzmine.bot;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;
import java.util.List;

public class PassportGenerator {

    // ==== Координаты под твой фон (поправь под passport.png) ====
    private static final int PHOTO_X = 40,  PHOTO_Y = 120, PHOTO_W = 180, PHOTO_H = 220;
    private static final int NICK_X  = 250, NICK_Y  = 180;
    private static final int PIN_X   = 250, PIN_Y   = 240;
    private static final int AVAIL_X = 250, AVAIL_Y = 300;
    private static final int AVAIL_LINE_H = 28;

    private final File imagesFolder;

    public PassportGenerator(File imagesFolder) {
        this.imagesFolder = imagesFolder;
    }

    public File generate(String nick, String uuid, PinsReader.PinData pins) throws Exception {
        File bgFile = new File(imagesFolder, "passport.png");
        if (!bgFile.exists()) throw new IllegalStateException("passport.png не найден в " + imagesFolder);

        BufferedImage bg = ImageIO.read(bgFile);
        Graphics2D g = bg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 1. Скин (2D-бюст)
        try {
            BufferedImage skin = downloadSkinBust(uuid, nick);
            g.drawImage(skin, PHOTO_X, PHOTO_Y, PHOTO_W, PHOTO_H, null);
        } catch (Exception e) {
            System.out.println("!!! Не удалось загрузить скин для " + nick + ": " + e);
            g.setColor(Color.DARK_GRAY);
            g.fillRect(PHOTO_X, PHOTO_Y, PHOTO_W, PHOTO_H);
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 16));
            g.drawString("NO SKIN", PHOTO_X + 50, PHOTO_Y + PHOTO_H / 2);
        }

        // 2. Ник
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.drawString(nick, NICK_X, NICK_Y);

        // 3. Текущий пин
        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        g.drawString("Текущий пин: " + pins.current, PIN_X, PIN_Y);

        // 4. Доступные пины
        g.drawString("Доступные пины:", AVAIL_X, AVAIL_Y);
        g.setFont(new Font("SansSerif", Font.PLAIN, 18));
        int y = AVAIL_Y + AVAIL_LINE_H;
        for (String p : pins.unlocked) {
            g.drawString("• " + p, AVAIL_X + 10, y);
            y += AVAIL_LINE_H;
        }

        g.dispose();

        File out = File.createTempFile("passport-", ".png");
        ImageIO.write(bg, "png", out);
        return out;
    }

    private BufferedImage downloadSkinBust(String uuid, String nick) throws Exception {
        // 2D-бюст (левая сторона). Можно заменить на /front
        URL url = new URL("https://mc-heads.net/body/" + nick + "/left");
        return ImageIO.read(url);
    }
}
