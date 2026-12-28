package cn.campus.club.ui;

import cn.campus.club.model.Models.Club;
import cn.campus.club.model.Models.Role;
import cn.campus.club.service.AuthService;
import cn.campus.club.service.AuthService.ClubChoice;
import cn.campus.club.service.RuleViolation;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

final class RegisterDialog extends JDialog {
    private final JComboBox<String> role = new JComboBox<>(new String[]{"学生", "负责人"});
    private final JTextField username = new JTextField(22);
    private final JTextField displayName = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);
    private final JPasswordField confirm = new JPasswordField(22);
    private final JComboBox<String> clubMode = new JComboBox<>(new String[]{"新建社团", "加入已有社团"});
    private final JTextField newClub = new JTextField(22);
    private final JComboBox<Club> existingClub = new JComboBox<>();
    private final JLabel clubModeLabel = new JLabel("社团");
    private final JLabel clubNameLabel = new JLabel("社团名称");
    private final JLabel existingClubLabel = new JLabel("选择社团");
    private final JLabel error = Ui.note("填写信息完成注册。");

    RegisterDialog(MainWindow owner, AuthService auth) {
        super(owner, "注册账号", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var page = Ui.page(8);
        JPanel fields = new ScrollableForm();
        fields.setOpaque(false);
        fields.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 4, 4, 4));
        addField(fields, "身份", role, 0);
        addField(fields, "账号", username, 1);
        addField(fields, "姓名", displayName, 2);
        addField(fields, "密码", password, 3);
        addField(fields, "确认密码", confirm, 4);
        addField(fields, clubModeLabel, clubMode, 5);
        addField(fields, clubNameLabel, newClub, 6);
        addField(fields, existingClubLabel, existingClub, 7);
        page.add(error, BorderLayout.NORTH);
        var scroll = new javax.swing.JScrollPane(fields);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(javax.swing.JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(Ui.PAPER);
        scroll.setPreferredSize(new java.awt.Dimension(380, 320));
        page.add(scroll, BorderLayout.CENTER);

        List<Club> clubs;
        try {
            clubs = auth.activities().allClubs();
        } catch (java.sql.SQLException exception) {
            clubs = List.of();
        }
        for (var club : clubs) {
            existingClub.addItem(club);
        }

        var register = Ui.button("注册", true);
        var cancel = Ui.button("返回", false);
        register.addActionListener(event -> submit(auth, register));
        cancel.addActionListener(event -> dispose());
        page.add(Ui.actions(register, cancel), BorderLayout.SOUTH);
        setContentPane(page);
        getRootPane().setDefaultButton(register);

        role.addActionListener(event -> updateClubVisibility());
        clubMode.addActionListener(event -> updateClubVisibility());
        updateClubVisibility();

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    private void updateClubVisibility() {
        boolean organizer = role.getSelectedIndex() == 1;
        clubModeLabel.setVisible(organizer);
        clubMode.setVisible(organizer);
        boolean newMode = clubMode.getSelectedIndex() == 0;
        clubNameLabel.setVisible(organizer && newMode);
        newClub.setVisible(organizer && newMode);
        existingClubLabel.setVisible(organizer && !newMode);
        existingClub.setVisible(organizer && !newMode);
    }

    private void submit(AuthService auth, JButton register) {
        String name = username.getText().strip();
        String display = displayName.getText().strip();
        char[] secret = password.getPassword();
        char[] again = confirm.getPassword();
        try {
            if (name.isEmpty() || display.isEmpty() || secret.length == 0) {
                error.setText("请填写账号、姓名和密码。");
                return;
            }
            if (!java.util.Arrays.equals(secret, again)) {
                error.setText("两次输入的密码不一致。");
                return;
            }
            Role selected = role.getSelectedIndex() == 0 ? Role.STUDENT : Role.ORGANIZER;
            ClubChoice club = null;
            if (selected == Role.ORGANIZER) {
                if (clubMode.getSelectedIndex() == 0) {
                    if (newClub.getText().isBlank()) {
                        error.setText("请填写社团名称。");
                        return;
                    }
                    club = ClubChoice.createNew(newClub.getText());
                } else {
                    var existing = (Club) existingClub.getSelectedItem();
                    if (existing == null) {
                        error.setText("暂无社团可选择，请改为新建社团。");
                        return;
                    }
                    club = ClubChoice.joinExisting(existing.id());
                }
            }
            try {
                auth.register(name, display, secret, selected, club);
                error.setText("注册成功，请使用该账号登录。");
                error.setForeground(Ui.PINE);
                register.setEnabled(false);
            } catch (RuleViolation violation) {
                error.setText(violation.getMessage());
                error.setForeground(new java.awt.Color(156, 44, 39));
            } catch (java.sql.SQLException exception) {
                error.setText("数据库操作失败，请检查 MySQL 连接后重试。");
                error.setForeground(new java.awt.Color(156, 44, 39));
            }
        } finally {
            java.util.Arrays.fill(secret, '\0');
            java.util.Arrays.fill(again, '\0');
        }
    }

    private static void addField(JPanel fields, String name, JComponent component, int row) {
        addField(fields, new JLabel(name), component, row);
    }

    private static void addField(JPanel fields, JLabel label, JComponent component, int row) {
        label.setForeground(Ui.INK);
        label.setLabelFor(component);
        component.getAccessibleContext().setAccessibleName(label.getText());
        if (component instanceof JTextField field) {
            Ui.styleField(field);
        }
        var constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.gridx = 0;
        constraints.anchor = GridBagConstraints.LINE_START;
        constraints.insets = new Insets(5, 5, 5, 11);
        fields.add(label, constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        fields.add(component, constraints);
    }

    private static final class ScrollableForm extends JPanel implements javax.swing.Scrollable {
        ScrollableForm() {
            super(new GridBagLayout());
        }

        @Override public java.awt.Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override public int getScrollableUnitIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return 20;
        }

        @Override public int getScrollableBlockIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height;
        }

        @Override public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
