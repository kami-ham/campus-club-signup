package cn.campus.club.ui;

import cn.campus.club.model.Models.Activity;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

final class Ui {
    // 南京信息工程大学视觉识别系统（VI）标准色
    static final Color INK = new Color(0, 0, 0);          // 深邃黑：正文文字
    static final Color BRAND = new Color(0, 103, 156);    // 南信大蓝：主色

    // 官方辅助色
    static final Color ENERGY_GREEN = new Color(49, 126, 112); // 能源绿：成功状态
    static final Color ERROR = new Color(167, 33, 38);         // 威严红：错误提示
    static final Color FOCUS = new Color(234, 195, 66);        // 活力黄：焦点描边
    static final Color SKY = new Color(101, 170, 221);         // 天空蓝：顶部色带
    static final Color BRAND_DARK = new Color(0, 78, 117);     // 南信大蓝加深：悬停/按下
    static final Color ON_BRAND_MUTED = new Color(206, 227, 240); // 蓝底上的次要文字

    // 以天空蓝、科技蓝为基调调和出的界面中性色
    static final Color MUTED = new Color(88, 104, 116);
    static final Color PAGE = new Color(243, 248, 252);
    static final Color LINE = new Color(214, 227, 237);
    static final Color TINT = new Color(227, 239, 248);   // 选中行、表头、页签底色
    static final Color PAPER = new Color(255, 255, 255);
    static final Color ALT_ROW = new Color(246, 250, 253);
    static final Color DISABLED = new Color(230, 236, 240);
    static final Color WAIT = new Color(138, 106, 18);    // 活力黄加深：候补文字
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");

    private Ui() {}

    static String date(LocalDateTime value) {
        return value == null ? "—" : DATE.format(value);
    }

    static JPanel page(int gap) {
        var panel = new BrandPanel(new BorderLayout(gap, gap), PAGE, 0.10f, 0.09f);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 24, 14, 24));
        return panel;
    }

    static JPanel actions(JComponent... items) {
        var panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 3));
        panel.setOpaque(false);
        for (var item : items) {
            panel.add(item);
        }
        return panel;
    }

    static JScrollPane scroll(JComponent component) {
        var scroll = new JScrollPane(component);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    static JLabel note(String text) {
        var label = new JLabel(text);
        label.setForeground(MUTED);
        return label;
    }

    static JLabel heading(String text) {
        var label = new JLabel(text);
        label.setForeground(INK);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 22f));
        return label;
    }

    static JPanel toolbar(String title, JPanel controls) {
        var panel = new JPanel(new BorderLayout(12, 0));
        panel.setOpaque(false);
        panel.add(heading(title), BorderLayout.WEST);
        panel.add(controls, BorderLayout.EAST);
        return panel;
    }

    static void styleField(JComponent field) {
        field.setBackground(PAPER);
        field.setForeground(INK);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(8, 11, 8, 11)));
    }

    static JButton button(String text, boolean primary) {
        return new ThemedButton(text, primary);
    }

    private static final class ThemedButton extends JButton {
        private final boolean primary;

        private ThemedButton(String text, boolean primary) {
            super(text);
            this.primary = primary;
            setContentAreaFilled(false);
            setOpaque(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(9, 15, 9, 15));
            setForeground(primary ? Color.WHITE : INK);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override public Color getForeground() {
            if (!isEnabled()) {
                return MUTED;
            }
            return primary ? Color.WHITE : INK;
        }

        @Override public Dimension getPreferredSize() {
            var size = super.getPreferredSize();
            return new Dimension(size.width, Math.max(36, size.height));
        }

        @Override protected void paintComponent(Graphics graphics) {
            var surface = (Graphics2D) graphics.create();
            surface.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = primary ? BRAND : PAPER;
            if (!isEnabled()) {
                fill = DISABLED;
            } else if (getModel().isPressed() || getModel().isRollover()) {
                fill = primary ? BRAND_DARK : TINT;
            }
            surface.setColor(fill);
            surface.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            if (!primary || hasFocus()) {
                surface.setColor(hasFocus() ? FOCUS : LINE);
                surface.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            surface.dispose();
            super.paintComponent(graphics);
        }
    }

    static String phase(Activity activity, LocalDateTime now) {
        if (!now.isBefore(activity.start())) {
            return "已开始";
        }
        if (!now.isBefore(activity.deadline())) {
            return "报名截止";
        }
        return activity.remaining() > 0 ? "报名中" : "可候补";
    }
}
