import javax.swing.*;
import java.awt.*;
import java.text.DecimalFormat;

public class UnitConverter extends JFrame {

    // 換算類型
    private static final String[] TYPES = {"長度", "重量", "溫度"};

    // 各類型的單位
    private static final String[] LENGTH_UNITS = {"公尺", "公分", "英吋", "英尺"};
    private static final String[] WEIGHT_UNITS = {"公斤", "公克", "磅", "盎司"};
    private static final String[] TEMP_UNITS   = {"攝氏", "華氏", "克氏"};

    // 對應「基準單位」的係數(長度基準:公尺;重量基準:公斤)
    private static final double[] LENGTH_FACTORS = {1.0, 0.01, 0.0254, 0.3048};
    private static final double[] WEIGHT_FACTORS = {1.0, 0.001, 0.45359237, 0.028349523125};

    private final JComboBox<String> typeBox = new JComboBox<>(TYPES);
    private final JComboBox<String> fromUnitBox = new JComboBox<>();
    private final JComboBox<String> toUnitBox = new JComboBox<>();
    private final JTextField inputField = new JTextField(12);
    private final JTextField resultField = new JTextField(12);
    private final JButton convertButton = new JButton("換算");

    public UnitConverter() {
        super("單位換算器");
        setSize(480, 280);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ===== NORTH:選換算類型 =====
        JPanel northPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        northPanel.add(new JLabel("換算類型:"));
        northPanel.add(typeBox);
        add(northPanel, BorderLayout.NORTH);

        // ===== CENTER:兩列(輸入列、結果列)=====
        JPanel centerPanel = new JPanel(new GridLayout(2, 1, 10, 10));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 20));
        row1.add(new JLabel("從:"));
        row1.add(inputField);
        row1.add(fromUnitBox);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 20));
        row2.add(new JLabel("到:"));
        resultField.setEditable(false); // 結果欄位只能顯示,不能輸入
        row2.add(resultField);
        row2.add(toUnitBox);

        centerPanel.add(row1);
        centerPanel.add(row2);
        add(centerPanel, BorderLayout.CENTER);

        // ===== SOUTH:換算按鈕 =====
        JPanel southPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        southPanel.add(convertButton);
        add(southPanel, BorderLayout.SOUTH);

        // ===== 事件處理 =====
        // 切換換算類型時,更新兩個單位下拉選單
        typeBox.addActionListener(e -> updateUnits());
        // 按下「換算」
        convertButton.addActionListener(e -> convert());
        // 在輸入欄按 Enter 也能換算
        inputField.addActionListener(e -> convert());
        // 改變單位時清除舊結果,避免畫面上留著過時的答案
        fromUnitBox.addActionListener(e -> resultField.setText(""));
        toUnitBox.addActionListener(e -> resultField.setText(""));

        updateUnits(); // 初始化單位選項
    }

    /** 依目前選的換算類型,重新填入兩個單位 JComboBox 的選項 */
    private void updateUnits() {
        String[] units = getUnits(typeBox.getSelectedIndex());

        fromUnitBox.setModel(new DefaultComboBoxModel<>(units));
        toUnitBox.setModel(new DefaultComboBoxModel<>(units));

        // 目標單位預設選第二個,避免一開始來源與目標相同
        toUnitBox.setSelectedIndex(1);

        resultField.setText("");
    }

    private String[] getUnits(int typeIndex) {
        switch (typeIndex) {
            case 0:  return LENGTH_UNITS;
            case 1:  return WEIGHT_UNITS;
            default: return TEMP_UNITS;
        }
    }

    /** 執行換算並把結果顯示在第二個 JTextField */
    private void convert() {
        String text = inputField.getText().trim();
        // 只接受一般數字格式;Double.parseDouble 會放行 "5d"、"NaN"、"Infinity" 這類字串
        if (!text.matches("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?")) {
            showError("請輸入有效的數字!");
            return;
        }
        double value = Double.parseDouble(text);

        int type = typeBox.getSelectedIndex();
        int from = fromUnitBox.getSelectedIndex();
        int to = toUnitBox.getSelectedIndex();
        double result;

        switch (type) {
            case 0:  // 長度:先換成公尺,再換成目標單位
                result = value * LENGTH_FACTORS[from] / LENGTH_FACTORS[to];
                break;
            case 1:  // 重量:先換成公斤,再換成目標單位
                result = value * WEIGHT_FACTORS[from] / WEIGHT_FACTORS[to];
                break;
            default: // 溫度:先換成攝氏,再換成目標單位
                // 溫度不可低於絕對零度(0 K)
                if (convertTemperature(value, from, 2) < 0) {
                    showError("溫度不可低於絕對零度(0 K = -273.15°C)!");
                    return;
                }
                result = convertTemperature(value, from, to);
                break;
        }

        resultField.setText(formatResult(result));
    }

    /** 格式化結果:避免出現 "-0",且很小的數字改用科學記號,不要被四捨五入成 0 */
    private String formatResult(double result) {
        String text = new DecimalFormat("0.######").format(result);
        if (text.equals("-0") || text.equals("0")) {
            if (result == 0) return "0";
            if (Math.abs(result) < 0.0000005) {
                return new DecimalFormat("0.######E0").format(result);
            }
            return "0";
        }
        return text;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "輸入錯誤", JOptionPane.ERROR_MESSAGE);
        resultField.setText("");
    }

    /** 溫度換算:0=攝氏、1=華氏、2=克氏 */
    private double convertTemperature(double value, int from, int to) {
        // 先轉成攝氏
        double celsius;
        switch (from) {
            case 0:  celsius = value; break;
            case 1:  celsius = (value - 32) * 5.0 / 9.0; break;
            default: celsius = value - 273.15; break;
        }
        // 再由攝氏轉成目標單位
        switch (to) {
            case 0:  return celsius;
            case 1:  return celsius * 9.0 / 5.0 + 32;
            default: return celsius + 273.15;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new UnitConverter().setVisible(true));
    }
}