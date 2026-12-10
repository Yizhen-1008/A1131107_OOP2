// Ch18_11, 骰子遊戲客戶端（延伸挑戰版：下注籌碼、豹子規則、排行榜、聊天室）
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.text.ParseException;
import java.util.List;
import javax.swing.*;

public class Ch18_11 extends JFrame {
    private DicePanel[] dice = new DicePanel[4];  // 0,1 玩家; 2,3 莊家
    private JLabel lblMsg = new JLabel("連線中...", JLabel.CENTER);
    private JLabel lblScore = new JLabel("勝0 敗0 和0", JLabel.CENTER);
    private JButton btnRoll = new JButton("擲骰子");
    private JButton btnRank = new JButton("排行榜");
    private JSpinner spnBet = new JSpinner(new SpinnerNumberModel(10, 1, 100, 1)); // 下注金額
    private JTextArea txtChat = new JTextArea(12, 18);   // 聊天室內容
    private JTextField txtSay = new JTextField();        // 聊天室輸入
    private JButton btnSay = new JButton("發送");
    private int win, lose, tie;
    private int chips = 100;                              // 目前籌碼（以伺服器回報為準）
    private boolean welcomed = false;                     // 是否已收到伺服器的 WELCOME
    private BufferedReader in;
    private PrintWriter out;

    public Ch18_11(String host, String name) throws IOException {
        super("網路骰子對戰 - " + name);
        Socket s = new Socket(host, 2525);            // 連上伺服器
        in = new BufferedReader(
                 new InputStreamReader(s.getInputStream(), "UTF-8"));
        out = new PrintWriter(new OutputStreamWriter(
                 s.getOutputStream(), "UTF-8"), true);   // 自動 flush

        JPanel board = new JPanel(new GridLayout(2, 3, 12, 12));
        board.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        Color blue = new Color(30, 110, 200);
        Color red = new Color(210, 60, 50);
        board.add(new JLabel("玩家", JLabel.CENTER));
        board.add(dice[0] = new DicePanel(blue));
        board.add(dice[1] = new DicePanel(blue));
        board.add(new JLabel("莊家", JLabel.CENTER));
        board.add(dice[2] = new DicePanel(red));
        board.add(dice[3] = new DicePanel(red));

        lblMsg.setFont(new Font(Font.DIALOG, Font.BOLD, 20));
        JPanel ctrl = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        ctrl.add(new JLabel("下注:"));
        spnBet.setPreferredSize(new Dimension(70, 28));
        ctrl.add(spnBet);
        ctrl.add(btnRoll);
        ctrl.add(btnRank);
        JPanel bottom = new JPanel(new GridLayout(3, 1, 5, 5));
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 15, 15, 15));
        bottom.add(lblMsg);
        bottom.add(lblScore);
        bottom.add(ctrl);

        // 聊天室
        txtChat.setEditable(false);
        txtChat.setLineWrap(true);
        JPanel chat = new JPanel(new BorderLayout(5, 5));
        chat.setBorder(BorderFactory.createTitledBorder("聊天室"));
        chat.add(new JScrollPane(txtChat), BorderLayout.CENTER);
        JPanel say = new JPanel(new BorderLayout(5, 0));
        say.add(txtSay, BorderLayout.CENTER);
        say.add(btnSay, BorderLayout.EAST);
        chat.add(say, BorderLayout.SOUTH);

        add(board, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        add(chat, BorderLayout.EAST);

        btnRoll.addActionListener(e -> roll());
        btnRank.addActionListener(e -> out.println("RANK"));
        btnSay.addActionListener(e -> say());
        txtSay.addActionListener(e -> say());         // 在輸入欄按 Enter 也能發送
        addWindowListener(new WindowAdapter() {   // 關窗時通知伺服器
            public void windowClosing(WindowEvent e) {
                out.println("BYE");
            }
        });
        setControls(false);           // 收到 WELCOME 之後才能操作
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        pack();
        setLocationRelativeTo(null);

        out.println("NAME " + name);  // 向伺服器報名字
        listen();                     // 開始接收伺服器訊息
    }

    // 擲骰：送出 ROLL 下注金額；結果由 listen() 收到後處理
    private void roll() {
        try {
            spnBet.commitEdit();      // 把直接打在欄位裡、還沒確認的數字也算進去
        } catch (ParseException e) {
            lblMsg.setText("下注金額必須是整數");
            return;
        }
        int bet = ((Number) spnBet.getValue()).intValue();
        btnRoll.setEnabled(false);
        out.println("ROLL " + bet);   // 例: ROLL 20
    }

    private void say() {
        String text = txtSay.getText().trim();
        if (text.isEmpty()) return;
        out.println("SAY " + text);   // 例: SAY 你好
        txtSay.setText("");
    }

    // 伺服器可能隨時推送聊天訊息，所以要有一條背景執行緒持續讀取，
    // 再依訊息開頭分流（不能只在按下 ROLL 之後才 readLine）
    private void listen() {
        new SwingWorker<Void, String>() {
            protected Void doInBackground() throws Exception {
                String line;
                while ((line = in.readLine()) != null)
                    publish(line);                 // 交給事件執行緒處理
                return null;
            }
            protected void process(List<String> lines) {
                for (String line : lines) handle(line);
            }
            protected void done() {
                lblMsg.setText("與伺服器的連線中斷");
                setControls(false);
            }
        }.execute();
    }

    // 依伺服器訊息的開頭判斷種類
    private void handle(String line) {
        if (line.startsWith("WELCOME ")) {             // WELCOME 小明 100
            String[] w = line.split(" ");
            chips = Integer.parseInt(w[2]);
            welcomed = true;
            lblMsg.setText("按「擲骰子」開始");
            updateScore();
            updateBetLimit();
            setControls(true);
        } else if (line.startsWith("CHAT ")) {         // CHAT 小明: 你好
            addChat(line.substring(5));
        } else if (line.startsWith("RANK")) {          // RANK 小明:3,小華:2
            showRank(line.substring(4).trim());
        } else if (line.startsWith("ERR ")) {          // ERR 錯誤說明
            if (!welcomed) {
                JOptionPane.showMessageDialog(this, line.substring(4)
                        + "\n請重新啟動並換一個名稱");
                System.exit(0);
            }
            lblMsg.setText(line.substring(4));
            if (chips > 0) btnRoll.setEnabled(true);
        } else {                                       // 擲骰結果 3,5,2,4,WIN,120
            animate(line.split(","));
        }
    }

    private void animate(String[] r) {                // 骰子滾動動畫
        int[] tick = {0};
        Timer t = new Timer(60, e -> {
            for (DicePanel d : dice)
                d.setValue((int) (Math.random() * 6) + 1);
            if (++tick[0] == 12) {
                ((Timer) e.getSource()).stop();
                showResult(r);
            }
        });
        t.start();
    }

    private void showResult(String[] r) {
        for (int i = 0; i < 4; i++)
            dice[i].setValue(Integer.parseInt(r[i]));
        int p = dice[0].getValue() + dice[1].getValue();
        int d = dice[2].getValue() + dice[3].getValue();
        int newChips = Integer.parseInt(r[5]);
        int delta = newChips - chips;                 // 這一局籌碼的變化
        chips = newChips;

        String msg;
        if (r[4].equals("WIN"))       { win++;  msg = "你贏了！"; }
        else if (r[4].equals("LOSE")) { lose++; msg = "莊家贏！"; }
        else                          { tie++;  msg = "平手！"; }
        msg += " " + p + " : " + d;
        if (delta != 0) msg += "  " + (delta > 0 ? "+" : "") + delta;
        // 豹子要特別標示，否則總和看起來像判錯
        if (dice[0].getValue() == dice[1].getValue()) msg += "  玩家豹子";
        if (dice[2].getValue() == dice[3].getValue()) msg += "  莊家豹子";
        lblMsg.setText(msg);
        updateScore();
        updateBetLimit();

        if (chips <= 0) {                             // 輸光就結束（結果訊息保留，結束提示放在戰績列）
            setControls(false);
            btnRank.setEnabled(true);                 // 輸光後仍可聊天、看排行榜
            txtSay.setEnabled(true);
            btnSay.setEnabled(true);
        } else {
            btnRoll.setEnabled(true);
        }
    }

    private void showRank(String body) {
        addChat("=== 排行榜 ===");
        if (body.isEmpty()) {
            addChat("目前還沒有人獲勝");
            return;
        }
        String[] entry = body.split(",");
        for (int i = 0; i < entry.length; i++) {
            String[] kv = entry[i].split(":");
            addChat((i + 1) + ". " + kv[0] + "  " + kv[1] + " 勝");
        }
    }

    private void addChat(String text) {
        txtChat.append(text + "\n");
        txtChat.setCaretPosition(txtChat.getDocument().getLength());   // 捲到最底
    }

    private void updateScore() {
        lblScore.setText("籌碼 " + chips + "　" + (chips <= 0 ? "遊戲結束　" : "")
                + "勝" + win + " 敗" + lose + " 和" + tie);
    }

    // 下注金額不能超過目前籌碼
    private void updateBetLimit() {
        if (chips < 1) return;
        SpinnerNumberModel m = (SpinnerNumberModel) spnBet.getModel();
        m.setMaximum(chips);
        if (((Number) m.getValue()).intValue() > chips) m.setValue(chips);
    }

    private void setControls(boolean on) {
        btnRoll.setEnabled(on);
        btnRank.setEnabled(on);
        spnBet.setEnabled(on);
        txtSay.setEnabled(on);
        btnSay.setEnabled(on);
    }

    public static void main(String[] args) {
        String host = (args.length > 0) ? args[0] : "127.0.0.1";
        SwingUtilities.invokeLater(() -> {
            String name = JOptionPane.showInputDialog("請輸入你的名稱:");
            if (name == null || name.trim().isEmpty()) return;
            try {
                new Ch18_11(host, name.trim()).setVisible(true);
            } catch (IOException e) {
                JOptionPane.showMessageDialog(null,
                        "無法連線，請先執行 Ch18_10 伺服器");
            }
        });
    }
}

// 骰子面板：用 Graphics 畫出 1~6 點（與課本相同）
class DicePanel extends JPanel {
    private int value = 1;
    private Color color;

    DicePanel(Color color) {
        this.color = color;
        setPreferredSize(new Dimension(90, 90));
    }

    void setValue(int v) { value = v; repaint(); }   // 改點數後重畫
    int getValue() { return value; }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth() - 10, h = getHeight() - 10;
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(5, 5, w, h, 20, 20);
        g2.setColor(color);
        g2.setStroke(new BasicStroke(3));
        g2.drawRoundRect(5, 5, w, h, 20, 20);

        int L = 5 + w / 4, M = 5 + w / 2, R = 5 + w * 3 / 4;   // 左中右
        int T = 5 + h / 4, C = 5 + h / 2, B = 5 + h * 3 / 4;   // 上中下
        int[][][] pips = {
            {},
            {{M, C}},
            {{L, T}, {R, B}},
            {{L, T}, {M, C}, {R, B}},
            {{L, T}, {R, T}, {L, B}, {R, B}},
            {{L, T}, {R, T}, {M, C}, {L, B}, {R, B}},
            {{L, T}, {R, T}, {L, C}, {R, C}, {L, B}, {R, B}}
        };
        int rad = w / 10;
        for (int[] p : pips[value])
            g2.fillOval(p[0] - rad, p[1] - rad, rad * 2, rad * 2);
    }
}
