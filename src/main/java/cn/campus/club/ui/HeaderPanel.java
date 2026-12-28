package cn.campus.club.ui;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.JPanel;

/**
 * 顶部品牌栏：南信大蓝渐变底、官方辅助图形云纹水印、底部活力黄到天空蓝的细色带。
 */
final class HeaderPanel extends JPanel {
    private static final int ACCENT_HEIGHT = 3;
    private static final BufferedImage CLOUD = load();

    HeaderPanel() {
        super(new BorderLayout(14, 0));
        setOpaque(false);
    }

    @Override protected void paintComponent(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 0, Ui.BRAND, getWidth(), 0, Ui.BRAND_DARK));
        g.fillRect(0, 0, getWidth(), getHeight());
        if (CLOUD != null) {
            int height = getHeight() + 46;
            int width = Math.round(height * CLOUD.getWidth() / (float) CLOUD.getHeight());
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f));
            g.drawImage(CLOUD, getWidth() - width - 24, (getHeight() - height) / 2, width, height, null);
            g.setComposite(AlphaComposite.SrcOver);
        }
        g.setPaint(new GradientPaint(0, getHeight() - ACCENT_HEIGHT, Ui.FOCUS,
                Math.min(getWidth(), 420), getHeight() - ACCENT_HEIGHT, Ui.SKY));
        g.fillRect(0, getHeight() - ACCENT_HEIGHT, getWidth(), ACCENT_HEIGHT);
        g.dispose();
    }

    private static BufferedImage load() {
        try (var input = HeaderPanel.class.getResourceAsStream("/images/nuist-cloud.png")) {
            return input == null ? null : ImageIO.read(input);
        } catch (IOException exception) {
            System.getLogger(HeaderPanel.class.getName())
                    .log(System.Logger.Level.WARNING, "Could not load header cloud motif", exception);
            return null;
        }
    }
}
