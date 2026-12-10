import javax.swing.*;
import java.awt.*;
import java.util.Locale;
import java.util.Random;

/**
 * Exercise 1:骰子模擬器
 * - 視窗標題「骰子模擬器」,400x320,關閉時結束程式,開啟時置中
 * - 中央 JLabel 顯示目前點數,字體 60pt
 * - 下方「擲骰子」按鈕
 * - 每按一次隨機產生 1~6 並更新顯示
 * - 視窗上方顯示「已擲 N 次,總和 M,平均 X.XX」
 * - 點數為 6 時文字變綠色,為 1 時變紅色,其餘黑色
 */
public class DiceSimulator {

    private final Random random = new Random();

    private final JLabel statsLabel = new JLabel("", SwingConstants.CENTER); // 上方統計
    private final JLabel diceLabel = new JLabel("?", SwingConstants.CENTER); // 中央點數
    private final JButton rollButton = new JButton("擲骰子");

    private int count = 0; // 已擲次數
    private int sum = 0;   // 點數總和

    public DiceSimulator() {
        diceLabel.setFont(new Font("Dialog", Font.BOLD, 60));
        statsLabel.setFont(new Font("Dialog", Font.PLAIN, 16));
        updateStats();

        // 按下按鈕:擲出 1~6 的隨機點數
        rollButton.addActionListener(e -> applyRoll(random.nextInt(6) + 1));
    }

    /** 處理一次擲骰結果:更新點數、統計與顏色 */
    void applyRoll(int value) {
        count++;
        sum += value;

        diceLabel.setText(String.valueOf(value));
        diceLabel.setForeground(colorFor(value));
        updateStats();
    }

    /** 6 → 綠色,1 → 紅色,其餘 → 黑色 */
    static Color colorFor(int value) {
        if (value == 6) return new Color(0, 160, 0);
        if (value == 1) return Color.RED;
        return Color.BLACK;
    }

    /** 更新上方「已擲 N 次,總和 M,平均 X.XX」 */
    private void updateStats() {
        // 還沒擲過時避免除以 0,平均顯示 0.00
        double average = (count == 0) ? 0.0 : (double) sum / count;
        // 指定 Locale.US,避免某些地區的小數點被印成逗號
        statsLabel.setText(String.format(Locale.US,
                "已擲 %d 次，總和 %d，平均 %.2f", count, sum, average));
    }

    /** 建立並顯示視窗 */
    public void show() {
        JFrame frame = new JFrame("骰子模擬器");
        frame.setSize(400, 320);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null); // 置中
        frame.setLayout(new BorderLayout(10, 10));

        frame.add(statsLabel, BorderLayout.NORTH);
        frame.add(diceLabel, BorderLayout.CENTER);

        JPanel southPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        southPanel.add(rollButton);
        frame.add(southPanel, BorderLayout.SOUTH);

        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new DiceSimulator().show());
    }
}
