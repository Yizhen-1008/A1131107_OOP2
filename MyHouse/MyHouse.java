import javax.swing.*;
import java.awt.*;

/**
 * 回家作業:我的小房子
 * 在 500x400 的畫布上用 Graphics 畫出風景畫。
 * 座標系統:左上角是 (0, 0),x 往右增加,y 往下增加。
 */
public class MyHouse extends JFrame {

    // TODO: 改成你自己的學號與姓名
    private static final String STUDENT_INFO = "B1234567 王小明";

    public MyHouse() {
        super("我的小房子");
        add(new HousePanel());
        pack(); // 依畫布的 preferredSize(500x400)調整視窗大小
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setResizable(false);
        setLocationRelativeTo(null);
    }

    /** 畫布:所有繪圖都寫在 paintComponent 裡 */
    static class HousePanel extends JPanel {

        public HousePanel() {
            setPreferredSize(new Dimension(500, 400));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);

            drawSkyAndGrass(g);
            drawSun(g);
            drawCloud(g);
            drawHouse(g, 150, 200); // 房子主體左上角座標,改這兩個數字就能移動房子
            drawSignature(g);
        }

        /** 1. 天空與草地:fillRect */
        private void drawSkyAndGrass(Graphics g) {
            g.setColor(new Color(135, 206, 235)); // 天藍色
            g.fillRect(0, 0, 500, 320);
            g.setColor(new Color(76, 175, 80));   // 草綠色
            g.fillRect(0, 320, 500, 80);
        }

        /** 2. 太陽:fillOval 畫圓,for 迴圈搭配 Math.cos / Math.sin 畫 8 條光芒 */
        private void drawSun(Graphics g) {
            int cx = 420, cy = 75, r = 40; // 圓心與半徑

            // 光芒:每 45 度一條,共 8 條,從 r+8 畫到 r+30
            g.setColor(new Color(255, 215, 0));
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                int x1 = cx + (int) ((r + 8) * Math.cos(angle));
                int y1 = cy + (int) ((r + 8) * Math.sin(angle));
                int x2 = cx + (int) ((r + 30) * Math.cos(angle));
                int y2 = cy + (int) ((r + 30) * Math.sin(angle));
                g.drawLine(x1, y1, x2, y2);
            }

            // 太陽本體(fillOval 的參數是左上角座標與寬高,所以要減去半徑)
            g.setColor(Color.YELLOW);
            g.fillOval(cx - r, cy - r, r * 2, r * 2);
        }

        /** 3. 雲朵:3 個互相重疊的白色 fillOval */
        private void drawCloud(Graphics g) {
            g.setColor(Color.WHITE);
            g.fillOval(60, 60, 80, 45);
            g.fillOval(100, 40, 90, 60);
            g.fillOval(150, 60, 70, 45);
        }

        /**
         * 4~7. 房屋主體、屋頂、門、窗戶
         * 只要給房子主體「左上角」的座標 (x, y),其他部分都用相對位置計算。
         * 想移動房子,只需要改呼叫時傳入的 x、y。
         */
        private void drawHouse(Graphics g, int x, int y) {
            // 尺寸(想放大縮小房子,改這裡)
            int bodyW = 200, bodyH = 150;  // 主體寬高
            int roofH = 100, eave = 20;    // 屋頂高度、屋簷往外伸出的距離
            int doorW = 50, doorH = 85;    // 門寬高
            int winSize = 50, winMargin = 20; // 窗戶大小、窗戶離牆邊的距離

            // 房屋主體:fillRect + drawRect
            g.setColor(new Color(253, 227, 177)); // 米色
            g.fillRect(x, y, bodyW, bodyH);
            g.setColor(Color.BLACK);
            g.drawRect(x, y, bodyW, bodyH);

            // 屋頂:只用 drawLine 畫三條線段組成三角形
            int apexX = x + bodyW / 2; // 屋頂頂點在主體正中央上方
            int apexY = y - roofH;
            g.setColor(Color.RED);
            g.drawLine(x - eave, y, apexX, apexY);         // 左斜邊
            g.drawLine(apexX, apexY, x + bodyW + eave, y); // 右斜邊
            g.drawLine(x - eave, y, x + bodyW + eave, y);  // 底邊

            // 門:水平置中,底部貼齊主體底部
            int doorX = x + (bodyW - doorW) / 2;
            int doorY = y + bodyH - doorH;
            g.setColor(new Color(139, 69, 19)); // 咖啡色
            g.fillRoundRect(doorX, doorY, doorW, doorH, 15, 15);
            g.setColor(Color.YELLOW);
            g.fillOval(doorX + doorW - 13, doorY + doorH / 2 - 2, 6, 6); // 門把

            // 窗戶:兩扇,分別靠左牆與右牆
            int winY = y + 25;
            drawWindow(g, x + winMargin, winY, winSize);
            drawWindow(g, x + bodyW - winMargin - winSize, winY, winSize);
        }

        /** 畫一扇窗戶,(x, y) 是左上角,size 是邊長 */
        private void drawWindow(Graphics g, int x, int y, int size) {
            g.setColor(Color.WHITE);
            g.fillRect(x, y, size, size);
            g.setColor(Color.BLACK);
            g.drawRect(x, y, size, size);
            g.drawLine(x + size / 2, y, x + size / 2, y + size); // 垂直線
            g.drawLine(x, y + size / 2, x + size, y + size / 2); // 水平線
        }

        /** 8. 在畫面角落簽名:drawString */
        private void drawSignature(Graphics g) {
            g.setColor(Color.BLACK);
            g.setFont(new Font("Dialog", Font.BOLD, 14));
            g.drawString(STUDENT_INFO, 10, 390);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MyHouse().setVisible(true));
    }
}
