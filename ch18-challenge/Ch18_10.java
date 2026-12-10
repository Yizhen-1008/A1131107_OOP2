// Ch18_10, 骰子遊戲伺服器（延伸挑戰版：下注籌碼、豹子規則、排行榜、聊天室）
//
// 通訊協定（一行一則訊息，UTF-8）
//   客戶端 → 伺服器
//     NAME 小明      設定玩家名稱（連線後第一件事）
//     ROLL 20        下注 20 枚籌碼並擲骰
//     RANK           查詢勝場前三名
//     SAY 你好       對所有玩家廣播聊天訊息
//     BYE            離線
//   伺服器 → 客戶端
//     WELCOME 小明 100                名稱設定成功，附上起始籌碼
//     3,5,2,4,WIN,120                 玩家兩顆,莊家兩顆,結果,目前籌碼（結果為 WIN / LOSE / TIE）
//     RANK 小明:3,小華:2              排行榜（勝場由多到少，最多三名）
//     CHAT 小明: 你好                 聊天室廣播
//     ERR 訊息                        指令錯誤
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Ch18_10 {
    static final int START_CHIPS = 100;

    // 排行榜：玩家名稱 → 勝場。HashMap 不是 thread-safe，每次存取都要包在 synchronized (wins) 裡
    static final Map<String, Integer> wins = new HashMap<>();
    // 保存所有連線玩家的 PrintWriter，聊天室廣播時逐一寫出
    static final List<PrintWriter> clients = new CopyOnWriteArrayList<>();
    // 目前在線的玩家名稱，避免兩個人用同一個名字
    static final Set<String> online = ConcurrentHashMap.newKeySet();

    public static void main(String[] args) throws IOException {
        ServerSocket svs = new ServerSocket(2525);
        System.out.println("骰子伺服器啟動，等候玩家連線...");
        while (true) {
            Socket s = svs.accept();                  // 等候玩家連線
            System.out.println("玩家加入: " + s.getInetAddress());
            new Thread(() -> serve(s)).start();   // 一位玩家一條執行緒
        }
    }

    static void serve(Socket s) {
        Random rnd = new Random();
        PrintWriter out = null;
        String name = null;          // 還沒收到 NAME 之前是 null
        int chips = START_CHIPS;     // 每位玩家自己的籌碼
        try (BufferedReader in = new BufferedReader(
                 new InputStreamReader(s.getInputStream(), "UTF-8"))) {
            out = new PrintWriter(new OutputStreamWriter(
                 s.getOutputStream(), "UTF-8"), true);
            clients.add(out);

            String line;
            while ((line = in.readLine()) != null) {   // 讀取玩家指令
                String[] part = line.trim().split(" ", 2);   // 指令 + 參數
                String cmd = part[0];
                String arg = (part.length > 1) ? part[1].trim() : "";

                if (cmd.equals("BYE")) {
                    break;

                } else if (cmd.equals("NAME")) {
                    if (name != null) {
                        out.println("ERR 名稱已經設定過了");
                    } else {
                        // 排行榜用 ":" 與 "," 分隔，名稱裡不能有這兩個字元
                        String n = arg.replaceAll("[,:]", "_");
                        if (n.length() > 12) n = n.substring(0, 12);
                        if (n.isEmpty()) {
                            out.println("ERR 名稱不能是空的");
                        } else if (!online.add(n)) {
                            out.println("ERR 名稱已被使用，請換一個");
                        } else {
                            name = n;
                            out.println("WELCOME " + name + " " + chips);
                            broadcast("CHAT 系統: " + name + " 加入了遊戲");
                        }
                    }

                } else if (cmd.equals("RANK")) {
                    out.println("RANK " + topThree());

                } else if (name == null) {
                    out.println("ERR 請先用 NAME 設定名稱");

                } else if (cmd.equals("SAY")) {
                    if (arg.isEmpty()) out.println("ERR 訊息不能是空的");
                    else broadcast("CHAT " + name + ": " + arg);

                } else if (cmd.equals("ROLL")) {
                    if (chips <= 0) {
                        out.println("ERR 籌碼已輸光，遊戲結束");
                        continue;
                    }
                    int bet;
                    try {
                        bet = Integer.parseInt(arg);
                    } catch (NumberFormatException e) {
                        out.println("ERR 下注金額必須是整數，例如 ROLL 20");
                        continue;
                    }
                    if (bet < 1 || bet > chips) {
                        out.println("ERR 下注金額必須在 1 到 " + chips + " 之間");
                        continue;
                    }

                    int p1 = roll(rnd), p2 = roll(rnd);   // 玩家兩顆
                    int d1 = roll(rnd), d2 = roll(rnd);   // 莊家兩顆
                    int j = judge(p1, p2, d1, d2);
                    String r;
                    if (j > 0) {
                        r = "WIN";
                        chips += bet;
                        addWin(name);
                    } else if (j < 0) {
                        r = "LOSE";
                        chips -= bet;
                    } else {
                        r = "TIE";
                    }
                    out.println(p1 + "," + p2 + "," + d1 + "," + d2
                                + "," + r + "," + chips);   // 例: 3,5,2,4,WIN,120

                } else {
                    out.println("ERR 未知的指令: " + cmd);
                }
            }
        } catch (IOException e) {
            System.out.println("連線中斷: " + e.getMessage());
        } finally {
            if (out != null) clients.remove(out);
            if (name != null) {
                online.remove(name);
                broadcast("CHAT 系統: " + name + " 離開了遊戲");
            }
            try { s.close(); } catch (IOException ignored) { }
        }
        System.out.println("玩家離開");
    }

    // 豹子規則：兩顆骰子點數相同稱為「豹子」。回傳 >0 玩家贏，<0 玩家輸，0 平手
    static int judge(int p1, int p2, int d1, int d2) {
        boolean pp = (p1 == p2), dp = (d1 == d2);
        if (pp && dp) return Integer.compare(p1, d1);   // 兩邊都是豹子：比點數
        if (pp) return 1;                               // 只有玩家是豹子：玩家贏
        if (dp) return -1;                              // 只有莊家是豹子：玩家輸
        return Integer.compare(p1 + p2, d1 + d2);       // 都不是豹子：比總和
    }

    // 聊天室：廣播給所有連線的玩家
    static void broadcast(String msg) {
        for (PrintWriter w : clients) w.println(msg);
    }

    static void addWin(String name) {
        synchronized (wins) {
            wins.merge(name, 1, Integer::sum);
        }
    }

    // 排行榜：勝場前三名，格式 "小明:3,小華:2"；勝場相同時依名稱排序，結果才固定
    static String topThree() {
        List<Map.Entry<String, Integer>> list;
        synchronized (wins) {
            list = new ArrayList<>(wins.entrySet());
        }
        list.sort((a, b) -> {
            int c = Integer.compare(b.getValue(), a.getValue());
            return (c != 0) ? c : a.getKey().compareTo(b.getKey());
        });
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            if (i > 0) sb.append(",");
            sb.append(list.get(i).getKey()).append(":").append(list.get(i).getValue());
        }
        return sb.toString();
    }

    static int roll(Random rnd) { return rnd.nextInt(6) + 1; }   // 1~6 點
}
