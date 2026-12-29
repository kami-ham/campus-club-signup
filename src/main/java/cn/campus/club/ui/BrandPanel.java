package cn.campus.club.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.JPanel;

/**
 * 浅色背景板：左上角叠云纹、右下角叠校徽水印，用于登录页右侧和各功能页面。
 */
final class BrandPanel extends JPanel {
    private static final BufferedImage EMBLEM = load("/images/nuist-emblem.png");
    private static final BufferedImage CLOUD = load("/images/nuist-cloud-brand.png");

    private final float emblemAlpha;
    private final float cloudAlpha;

    BrandPanel(LayoutManager layout, Color background, float emblemAlpha, float cloudAlpha) {
        super(layout);
        this.emblemAlpha = emblemAlpha;
        this.cloudAlpha = cloudAlpha;
        setOpaque(true);
        setBackground(background);
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        int min = Math.min(getWidth(), getHeight());
        if (CLOUD != null) {
            int height = Math.round(min * 0.42f);
            int width = Math.round(height * CLOUD.getWidth() / (float) CLOUD.getHeight());
            draw(g, CLOUD, -Math.round(width * 0.22f), -Math.round(height * 0.18f), width, height, cloudAlpha);
        }
        if (EMBLEM != null) {
            int size = Math.round(min * 0.62f);
            if (size >= 48) {
                draw(g, EMBLEM, getWidth() - Math.round(size * 0.82f),
                        getHeight() - Math.round(size * 0.82f), size, size, emblemAlpha);
            }
        }
        g.dispose();
    }

    static void drawEmblem(Graphics2D graphics, int x, int y, int size, float alpha) {
        draw(graphics, EMBLEM, x, y, size, size, alpha);
    }

    static void drawCloud(Graphics2D graphics, int x, int y, int width, int height, float alpha) {
        draw(graphics, CLOUD, x, y, width, height, alpha);
    }

    private static void draw(Graphics2D graphics, BufferedImage image, int x, int y, int width, int height, float alpha) {
        if (image == null) {
            return;
        }
        var old = graphics.getComposite();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        graphics.drawImage(image, x, y, width, height, null);
        graphics.setComposite(old);
    }

    private static BufferedImage load(String path) {
        try (var input = BrandPanel.class.getResourceAsStream(path)) {
            return input == null ? null : ImageIO.read(input);
        } catch (IOException exception) {
            System.getLogger(BrandPanel.class.getName())
                    .log(System.Logger.Level.WARNING, "Could not load brand watermark " + path, exception);
            return null;
        }
    }
}
