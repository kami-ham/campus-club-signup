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
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

final class RegisterDialog extends JDialog {
    private final JComboBox<String> role = new JComboBox<>(new String[]{"学生", "负责人"});
    private final JTextField username = new JTextField(22);
    private final JTextField displayName = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);
    private final JPasswordField confirm = new JPasswordField(22);
    private final JComboBox<String> clubMode = new JComboBox<>(new String[]{"新建社团", "申请加入已有社团"});
    private final JTextField newClub = new JTextField(22);
    private final JComboBox<Club> existingClub = new JComboBox<>();
    private final JLabel clubModeLabel = new JLabel("社团");
    private final JLabel clubNameLabel = new JLabel("社团名称");
    private final JLabel existingClubLabel = new JLabel("选择社团");
    private final JLabel error = Ui.note("填写信息完成注册。");
    private final JButton register = Ui.button("注册", true);
    private final JButton cancel = Ui.button("返回", false);
    private final AuthService auth;
    private boolean loading;
    record Result(String username, Role role, String message) {}
    private Result result;

    RegisterDialog(MainWindow owner, AuthService auth) {
        super(owner, "注册账号", true);
        this.auth = auth;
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
        scroll.setPreferredSize(new java.awt.Dimension(425, 355));
        page.add(scroll, BorderLayout.CENTER);

        register.addActionListener(event -> submit());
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

    Result result() {
        return result;
    }

    private void updateClubVisibility() {
        boolean organizer = role.getSelectedIndex() == 1;
        boolean joining = organizer && clubMode.getSelectedIndex() == 1;
        clubModeLabel.setVisible(organizer);
        clubMode.setVisible(organizer);
        clubNameLabel.setVisible(organizer && !joining);
        newClub.setVisible(organizer && !joining);
        existingClubLabel.setVisible(joining);
        existingClub.setVisible(joining);
        register.setEnabled(!joining || !loading);
        note(joining ? "申请须经社团原负责人同意后才能管理活动。" : "填写信息完成注册。", false);
        if (joining && existingClub.getItemCount() == 0 && !loading) {
            loadClubs();
        }
    }

    private void loadClubs() {
        loading = true;
        register.setEnabled(false);
        note("正在读取社团…", false);
        new SwingWorker<List<Club>, Void>() {
            @Override protected List<Club> doInBackground() throws Exception {
                return auth.availableClubs();
            }

            @Override protected void done() {
                loading = false;
                if (!isDisplayable()) {
                    return;
                }
                try {
                    for (var club : get()) {
                        existingClub.addItem(club);
                    }
                    if (existingClub.isVisible()) {
                        boolean empty = existingClub.getItemCount() == 0;
                        note(empty ? "暂无社团可选择，请改为新建社团。" : "申请须经社团原负责人同意后才能管理活动。", empty);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException exception) {
                    if (existingClub.isVisible()) {
                        note("社团读取失败，请检查数据库后重试。", true);
                    }
                }
                if (existingClub.isVisible()) {
                    register.setEnabled(true);
                }
            }
        }.execute();
    }

    private void submit() {
        String name = username.getText().strip();
        String display = displayName.getText().strip();
        Role selected = role.getSelectedIndex() == 0 ? Role.STUDENT : Role.ORGANIZER;
        boolean joining = selected == Role.ORGANIZER && clubMode.getSelectedIndex() == 1;
        if (name.isEmpty() || display.isEmpty()) {
            note("请填写账号和姓名。", true);
            return;
        }
        if (joining && existingClub.getSelectedItem() == null) {
            if (!loading) {
                loadClubs();
            }
            return;
        }
        ClubChoice club = selected == Role.STUDENT ? null : joining
                ? ClubChoice.joinExisting(((Club) existingClub.getSelectedItem()).id())
                : ClubChoice.createNew(newClub.getText());

        char[] secret = password.getPassword();
        char[] again = confirm.getPassword();
        boolean same = Arrays.equals(secret, again);
        Arrays.fill(again, '\0');
        if (!same) {
            Arrays.fill(secret, '\0');
            note("两次输入的密码不一致。", true);
            return;
        }
        setSubmitting(true);
        note("正在注册…", false);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                try {
                    auth.register(name, display, secret, selected, club);
                    return null;
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }

            @Override protected void done() {
                try {
                    get();
                    result = new Result(name, selected, joining ? "注册成功，申请已提交，待社团原负责人审核后即可管理活动。"
                            : "注册成功，请输入密码登录。");
                    dispose();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    note("操作已中断，请先确认注册结果。", true);
                } catch (ExecutionException exception) {
                    note(exception.getCause() instanceof RuleViolation violation ? violation.getMessage()
                            : "注册失败，请检查数据库连接和建表脚本。", true);
                } finally {
                    setSubmitting(false);
                }
            }
        }.execute();
    }

    private void note(String text, boolean failed) {
        error.setForeground(failed ? Ui.ERROR : Ui.MUTED);
        error.setText(text);
    }

    private void setSubmitting(boolean submitting) {
        setDefaultCloseOperation(submitting ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
        for (var field : List.of(role, username, displayName, password, confirm, clubMode, newClub,
                existingClub, register, cancel)) {
            field.setEnabled(!submitting);
        }
    }

    @Override public void dispose() {
        password.setText("");
        confirm.setText("");
        super.dispose();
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
