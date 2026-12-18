import javax.swing.*;
import javax.sound.sampled.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** JDK 17, no external dependencies. Game and voice use independent TCP streams. */
public class BombProtocol {
    static final String[] COLORS = {"紅", "藍", "黃", "綠", "白"};
    static final SecureRandom RANDOM = new SecureRandom();
    static final AudioFormat FORMAT = new AudioFormat(16000, 16, 1, true, false);
    static void background(Runnable r) { Thread t = new Thread(r); t.setDaemon(true); t.start(); }
    static String token() { return UUID.randomUUID().toString(); }
    static BufferedReader reader(Socket s) throws IOException {
        return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
    }
    static PrintWriter writer(Socket s) throws IOException {
        return new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
    }
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("server")) {
            new Server(args.length > 1 ? Integer.parseInt(args[1]) : 5000).run();
        } else {
            SwingUtilities.invokeLater(() -> new Client().show());
        }
    }
    static final String[] MANUAL = {
        """
01 / 電線解除：

規則一｜若有任何紅線，剪掉第 3 條。

規則二｜若黃色線至少有 2 條，且存在藍線，將「最左邊的藍線」剪掉。若沒有藍線，這條規則不做任何事。

規則三｜若有任何綠線，規則一失效！改將第 1 條剪掉。

保底規則｜沒有紅線、也沒有綠線時，將第 1 條剪掉。
        """,
        """
02 / 密碼鎖：

將序號由左至右記為 A、B、C、D。密碼同樣由左至右輸入四位。
燈號代碼 L：紅燈 = 0、藍燈 = 1、綠燈 = 2。
N = 第一頁算出剪掉的「總條數」。
T = 三角形按鈕數，O = 圓形按鈕數，S = 正方形按鈕數。
Y = 黃線數，G = 綠線數。
所有算式最後只取個位數，例如 16 變成 6。

第一位｜依優先順序只選一項：
① 若 T ≥ 2：取 A + 2 × T。
② 否則，若圓形與正方形都有出現：取 A + O + S + L。
③ 否則：取 A + 1。

第二位｜若 Y ≥ 2：取 B + Y + N；否則取 B + 1。

第三位｜若 G ≥ 2：取 D + 3 × G；否則取 C + 1。

第四位｜若紅線與綠線都有出現：取 C + 最左藍線編號 + T。沒有藍線時，其編號以 0 代入。
否則：取 D + L + N。
        """,
        """
03 / 按鈕順序：條件選擇與反轉

按鈕由左至右編號 1～5。顏色固定為紅、藍、黃、綠、白，形狀每局隨機。可重複按同一顆。

第一顆｜若有任何綠線，忽略燈號：
選最左三角形；沒有三角形則選最左圓形；兩者都沒有則選第 1 顆。
若沒有綠線，改看燈號：
紅燈 → 藍色按鈕。
藍燈 → 最右正方形；沒有則第 5 顆。
綠燈 → 最左圓形；沒有則第 1 顆。

第二顆｜由上到下只選第一項符合的規則：
① 黃線至少 2 條且存在藍線 → 藍色按鈕。
② 否則，三角形按鈕至少 2 顆 → 最右三角形。
③ 否則 → 第 3 顆。

第三顆｜若必剪線總條數 N = 2，重複候選順序的第一顆。
若 N = 1 且序號是偶數：選最右圓形，沒有則第 5 顆。
若 N = 1 且序號是奇數：選最左正方形，沒有則第 5 顆。

最終反轉｜白線至少 2 條時，將三顆候選順序整組倒過來，例如 1、3、5 改為 5、3、1。否則維持原順序。

共同規則：倒數歸零爆炸；所有模組解除才獲勝。密碼第三次或按鈕第三組錯誤爆炸。
        """
    };
    static final String[] EASY_MANUAL = {
        "01 / 簡單模式：電線解除\n\n只需要剪一條線。\n有紅線 → 剪最左邊的紅線。\n沒有紅線 → 剪第 1 條。\n\n電線由左至右編號 1～5。剪錯不會爆炸，可繼續找正確的線。",
        "02 / 簡單模式：密碼鎖\n\n將機器上的四位序號倒過來，就是密碼。\n例如：1234 → 4321；1200 → 0021。\n\n不需要計算燈號、電線或形狀數量。\n輸入四位後按確認，第三次密碼錯誤會爆炸。",
        "03 / 簡單模式：按鈕順序\n\n只看機器的警示燈，不用看按鈕形狀。\n紅燈 → 紅、藍、黃（1、2、3）。\n藍燈 → 藍、黃、綠（2、3、4）。\n綠燈 → 綠、黃、紅（4、3、1）。\n\n按鈕由左至右固定為紅、藍、黃、綠、白。\n完整按三顆才判定，錯誤後重新輸入整組；第三組錯誤會爆炸。\n\n每局 5 分 30 秒，倒數歸零爆炸。三個模組可任意順序解除，全部解除才獲勝。"
    };
    enum Difficulty { EASY, ADVANCED }
    enum Phase { WAITING, PLAYING, WON, LOST }
    interface Rule { String apply(Room room, String value); }
    static final class WireRule implements Rule {
        public String apply(Room r, String value) {
            int i;
            try { i = Integer.parseInt(value); } catch (NumberFormatException e) { return "無效電線"; }
            if (i < 0 || i >= 5 || r.cut[i]) return "這條線無法再剪";
            r.cut[i] = true;
            if (r.required[i]) {
                boolean complete=true;for(int j=0;j<5;j++)if(r.required[j]&&!r.cut[j])complete=false;
                if(complete){r.done[0]=true;return "電線模組已解除";}
                return "尚未解除，繼續依說明書操作";
            }
            if (i == r.danger) { r.end(Phase.LOST, "剪到危險線，炸彈爆炸！"); return "危險線！"; }
            return "無效線：沒有解除，也沒有爆炸";
        }
    }
    static final class PasswordRule implements Rule {
        public String apply(Room r, String value) {
            if (!value.matches("[0-9]{4}")) return "請輸入四位數字（格式錯誤不扣次數）";
            if (value.equals(r.password)) { r.done[1] = true; return "密碼模組已解除"; }
            if (++r.passwordErrors == 3) r.end(Phase.LOST, "密碼第三次錯誤，炸彈爆炸！");
            return "密碼錯誤，剩餘 " + (3-r.passwordErrors) + " 次";
        }
    }
    static final class ButtonRule implements Rule {
        public String apply(Room r, String value) {
            int i;
            try { i = Integer.parseInt(value); } catch (NumberFormatException e) { return "無效按鈕"; }
            if (i < 0 || i >= 5) return "無效按鈕";
            r.buttonInput[r.progress++] = i;
            if(r.progress < r.sequence.length) return "已輸入 " + r.progress + " / 3 顆按鈕";
            boolean correct=Arrays.equals(r.buttonInput,r.sequence);
            r.progress=0;
            if(correct){r.done[2]=true;return "按鈕模組已解除";}
            if (++r.buttonErrors == 3) r.end(Phase.LOST, "按鈕第三組錯誤，炸彈爆炸！");
            return "這組順序錯誤，請重新輸入三顆；剩餘 " + (3-r.buttonErrors) + " 次";
        }
    }
    static String digits(int[] a){StringBuilder b=new StringBuilder();for(int i:a)b.append(i);return b.toString();}
    static int count(int[] a,int value){int n=0;for(int x:a)if(x==value)n++;return n;}
    static int first(int[] a,int value,int fallback){for(int i=0;i<a.length;i++)if(a[i]==value)return i;return fallback;}
    static int last(int[] a,int value,int fallback){for(int i=a.length-1;i>=0;i--)if(a[i]==value)return i;return fallback;}
    /** One immutable observation set determines all three answers. Cuts never change observations. */
    static void derivePuzzle(Room r){
        if(r.difficulty==Difficulty.EASY){
            r.required=new boolean[5];r.required[first(r.wireColors,0,0)]=true;
            r.danger=-1;
            r.password=new StringBuilder(String.format(Locale.ROOT,"%04d",r.serial)).reverse().toString();
            r.sequence=switch(r.lamp){case 0->new int[]{0,1,2};case 1->new int[]{1,2,3};default->new int[]{3,2,0};};
            return;
        }
        int red=count(r.wireColors,0),yellow=count(r.wireColors,2),green=count(r.wireColors,3),white=count(r.wireColors,4);
        int blue=first(r.wireColors,1,-1),tri=count(r.buttonShapes,3),circle=count(r.buttonShapes,1),square=count(r.buttonShapes,2);
        r.required=new boolean[5];r.required[red>0&&green==0?2:0]=true;
        if(yellow>=2&&blue>=0)r.required[blue]=true;
        int needed=0;for(boolean b:r.required)if(b)needed++;
        for(int i=4;i>=0;i--)if(!r.required[i]){r.danger=i;break;}
        int a=r.serial/1000,b=r.serial/100%10,c=r.serial/10%10,d=r.serial%10;
        int d1=tri>=2?(a+2*tri)%10:circle>0&&square>0?(a+circle+square+r.lamp)%10:(a+1)%10;
        int d2=yellow>=2?(b+yellow+needed)%10:(b+1)%10;
        int d3=green>=2?(d+3*green)%10:(c+1)%10;
        int d4=red>0&&green>0?(c+(blue<0?0:blue+1)+tri)%10:(d+r.lamp+needed)%10;
        r.password=""+d1+d2+d3+d4;
        int p1;
        if(green>0)p1=first(r.buttonShapes,3,first(r.buttonShapes,1,0));
        else p1=switch(r.lamp){case 0->1;case 1->last(r.buttonShapes,2,4);default->first(r.buttonShapes,1,0);};
        int p2=yellow>=2&&blue>=0?1:tri>=2?last(r.buttonShapes,3,2):2;
        int p3=needed==2?p1:r.serial%2==0?last(r.buttonShapes,1,4):first(r.buttonShapes,2,4);
        r.sequence=white>=2?new int[]{p3,p2,p1}:new int[]{p1,p2,p3};
    }
    static final Rule[] RULES = { new WireRule(), new PasswordRule(), new ButtonRule() };
    static final class Room {
        final String id; final Peer[] players = new Peer[2];
        Phase phase = Phase.WAITING;
        Difficulty difficulty = Difficulty.EASY;
        long lobbyRevision = 0;
        boolean[] cut = new boolean[5], done = new boolean[3];
        int danger, serial, lamp, progress, passwordErrors, buttonErrors;
        int[] wireColors=new int[5],buttonShapes=new int[5];boolean[] required=new boolean[5];
        int[] buttonInput = new int[3]; int[] sequence; String password; long deadline; final int duration = 330;
        Room(String id) { this.id = id; }
        boolean member(Peer p){return players[0]==p||players[1]==p;}
        Peer rolePlayer(int role){for(Peer p:players)if(p!=null&&p.role==role)return p;return null;}
        void clearReady(){for(Peer p:players)if(p!=null)p.ready=false;}
        synchronized void lobby(){
            String message="LOBBY|"+id;
            for(Peer p:players)message+="|"+(p==null?-2:p.role)+"|"+(p!=null&&p.ready?1:0);
            broadcast(message+"|"+duration+"|"+phase+"|"+difficulty+"|"+(++lobbyRevision));
        }
        synchronized void choose(Peer p,String value){
            if(!member(p)||phase!=Phase.WAITING){p.send("ERROR|只能在等待房間選角");return;}
            int selected;try{selected=Integer.parseInt(value);}catch(NumberFormatException e){return;}
            if(selected< -1||selected>1)return;
            Peer owner=selected<0?null:rolePlayer(selected);
            if(owner!=null&&owner!=p){p.send("ERROR|這個角色已被隊友選擇，請選另一個");return;}
            if(p.role!=selected){p.role=selected;clearReady();broadcast("NOTICE|角色已更新，雙方請重新確認開始");}
            lobby();
        }
        synchronized void selectDifficulty(Peer p,String value){
            if(!member(p)||phase!=Phase.WAITING){p.send("ERROR|只能在等待房間切換模式");return;}
            Difficulty selected;
            try{selected=Difficulty.valueOf(value);}catch(IllegalArgumentException e){p.send("ERROR|無效模式");return;}
            if(difficulty!=selected){difficulty=selected;clearReady();broadcast("NOTICE|模式已切換為"+(selected==Difficulty.EASY?"簡單":"進階")+"，雙方請重新確認開始");}
            lobby();state();
        }
        synchronized void configure(Peer p,String seconds){
            if(!member(p)||phase!=Phase.WAITING)return;
            lobby();state();
        }
        synchronized void ready(Peer p,boolean value){
            if(!member(p)||phase!=Phase.WAITING){p.send("ERROR|請先返回等待房間");return;}
            if(players[0]==null||players[1]==null||rolePlayer(0)==null||rolePlayer(1)==null){p.send("ERROR|需要兩人到齊，且各自選好不同角色");return;}
            p.ready=value;lobby();
            if(players[0].ready&&players[1].ready)start();
        }
        synchronized void rematch(Peer p){
            if(!member(p)||phase==Phase.PLAYING)return;
            phase=Phase.WAITING;clearReady();lobby();state();
        }
        private synchronized void start() {
            if(phase!=Phase.WAITING||players[0]==null||players[1]==null||!players[0].ready||!players[1].ready||rolePlayer(0)==null||rolePlayer(1)==null)return;
            serial = 1000 + RANDOM.nextInt(9000); lamp = RANDOM.nextInt(3);
            for(int j=0;j<5;j++){wireColors[j]=RANDOM.nextInt(5);buttonShapes[j]=1+RANDOM.nextInt(3);}
            derivePuzzle(this);
            buttonInput=new int[3]; cut = new boolean[5]; done = new boolean[3]; progress = passwordErrors = buttonErrors = 0;
            phase = Phase.PLAYING; deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(duration);
            for(Peer p:players)p.send("GAME_BEGIN|"+p.role+"|"+duration);
            rolePlayer(0).send("PANEL|" + serial + "|" + lamp + "|" + digits(wireColors) + "|" + digits(buttonShapes));
            String manual="MANUAL";for(String page:(difficulty==Difficulty.EASY?EASY_MANUAL:MANUAL))manual+="|"+Base64.getEncoder().encodeToString(page.getBytes(StandardCharsets.UTF_8));
            rolePlayer(1).send(manual);
            broadcast("NOTICE|遊戲開始！"); state();
        }
        synchronized int remaining() { return (int)Math.max(0, (deadline-System.nanoTime()+999999999L)/1000000000L); }
        synchronized void action(Peer p, String module, String value) {
            if (!member(p) || p.role!=0 || phase != Phase.PLAYING) { p.send("ERROR|目前不允許操作"); return; }
            if (remaining() == 0) { end(Phase.LOST,"時間到，炸彈爆炸！"); state(); return; }
            int m;
            try { m = Integer.parseInt(module); } catch(NumberFormatException e) { return; }
            if (m < 0 || m > 2 || done[m]) return;
            String result = RULES[m].apply(this,value);
            broadcast("NOTICE|" + result);
            if (phase == Phase.PLAYING && done[0] && done[1] && done[2]) end(Phase.WON,"全部模組已解除，合作成功！");
            state();
        }
        synchronized void tick() {
            if (phase == Phase.PLAYING) {
                if (remaining() == 0) end(Phase.LOST,"時間到，炸彈爆炸！");
                state();
            }
        }
        synchronized void end(Phase result, String message) {
            if (phase != Phase.PLAYING) return;
            phase = result;if(result==Phase.WON)broadcast("EFFECT|SUCCESS"); if(result==Phase.LOST&&!message.contains("離線"))broadcast("EFFECT|EXPLOSION"); broadcast("NOTICE|" + message);
        }
        synchronized void state() {
            String flags = ""; for (boolean b: done) flags += b ? '1':'0';
            String cuts = ""; for (boolean b: cut) cuts += b ? '1':'0';
            broadcast("STATE|"+phase+"|"+(phase==Phase.WAITING?duration:remaining())+"|"+passwordErrors+"|"+buttonErrors+"|"+flags+"|"+cuts+"|"+progress);
        }
        synchronized void broadcast(String s) { for(Peer p:players) if(p!=null) p.send(s); }
        synchronized void leave(Peer p) {
            for(int i=0;i<2;i++) if(players[i]==p) players[i]=null;
            if(phase==Phase.PLAYING) end(Phase.LOST,"隊友離線，本局結束");
            phase=Phase.WAITING;clearReady();broadcast("NOTICE|隊友已離線，請等待新玩家並重新準備");lobby();state();
        }
    }
    static final class Server {
        final int port; final Map<String,Room> rooms = new ConcurrentHashMap<>();
        final Map<String,Peer> sessions = new ConcurrentHashMap<>();
        Server(int port) { this.port=port; }
        void run() throws IOException {
            try(ServerSocket game = new ServerSocket(port); ServerSocket voice = new ServerSocket(port+1)) {
                System.out.println("失控說明書 Server：遊戲 " + port + "，語音 " + (port+1));
                background(() -> { while(!voice.isClosed()) try { Socket s=voice.accept(); background(() -> voice(s)); } catch(IOException e) { break; } });
                ScheduledExecutorService clock=Executors.newSingleThreadScheduledExecutor();
                clock.scheduleAtFixedRate(() -> rooms.values().forEach(Room::tick),0,200,TimeUnit.MILLISECONDS);
                try { while(true) { Socket s=game.accept(); background(() -> new Peer(this,s).run()); } }
                finally { clock.shutdownNow(); }
            }
        }
        void voice(Socket s) {
            Peer p=null;
            try(s) {
                s.setSoTimeout(10000); DataInputStream in=new DataInputStream(s.getInputStream());
                String key=in.readUTF(); p=sessions.get(key);
                if(p==null || p.room==null) return;
                synchronized(p) { if(p.voice!=null) return; p.voice=s; }
                s.setSoTimeout(0);
                byte[] data=new byte[640];
                while(true) {
                    in.readFully(data);
                    Peer other;
                    synchronized(p.room) { other=p.room.players[1-p.slot]; }
                    Socket destination=other==null?null:other.voice;
                    if(destination!=null) {
                        try { synchronized(other.voiceLock) { destination.getOutputStream().write(data); } }
                        catch(IOException e) { try { destination.close(); } catch(IOException ignored) {} }
                    }
                }
            } catch(IOException ignored) {} finally { if(p!=null && p.voice==s) p.voice=null; }
        }
    }
    static final class Peer {
        final Server server; final Socket socket; final String key=token();
        final Object voiceLock=new Object(); volatile Socket voice;
        PrintWriter out; Room room; int role=-1,slot=-1;boolean ready;
        Peer(Server server,Socket socket) { this.server=server; this.socket=socket; }
        synchronized void send(String s) { if(out!=null) out.println(s); }
        void run() {
            try(socket) {
                out=writer(socket); BufferedReader in=reader(socket);
                String line;
                while((line=in.readLine())!=null) {
                    if(line.length()>256) break;
                    String[] a=line.split("\\|",-1);
                    if(a[0].equals("JOIN") && a.length==2 && room==null) {
                        if(!a[1].matches("[A-Za-z0-9_-]{1,24}")) { send("ERROR|房號請使用 1～24 個英數字、底線或減號"); continue; }
                        synchronized(server.rooms) {
                            Room r=server.rooms.get(a[1]);
                            if(r==null) { if(server.rooms.size()>=100) { send("ERROR|房間已滿"); continue; } r=new Room(a[1]); server.rooms.put(a[1],r); }
                            synchronized(r) {
                                slot=r.players[0]==null?0:1;
                                if(r.players[slot]!=null) { send("ERROR|房間已滿"); continue; }
                                room=r; r.players[slot]=this; server.sessions.put(key,this);
                                send("WELCOME|"+slot+"|"+key);r.clearReady();r.broadcast("NOTICE|玩家已加入房間 "+r.id);r.lobby();r.state();
                            }
                        }
                    } else if(room!=null && a[0].equals("ROLE_SELECT") && a.length==2) room.choose(this,a[1]);
                    else if(room!=null && a[0].equals("MODE") && a.length==2) room.selectDifficulty(this,a[1]);
                    else if(room!=null && a[0].equals("CONFIG") && a.length==2) room.configure(this,a[1]);
                    else if(room!=null && a[0].equals("READY") && a.length==2) room.ready(this,a[1].equals("1"));
                    else if(room!=null && a[0].equals("REMATCH") && a.length==1) room.rematch(this);
                    else if(room!=null && a[0].equals("ACTION") && a.length==3) room.action(this,a[1],a[2]);
                }
            } catch(IOException ignored) {} finally {
                server.sessions.remove(key);
                if(voice!=null) try { voice.close(); } catch(IOException ignored) {}
                if(room!=null) synchronized(server.rooms) {
                    room.leave(this);
                    if(room.players[0]==null && room.players[1]==null) server.rooms.remove(room.id,room);
                }
            }
        }
    }
    interface StateListener { void changed(String[] state); }
    static final class GameModel {
        final List<StateListener> listeners=new ArrayList<>();
        void subscribe(StateListener listener) { listeners.add(listener); }
        void update(String[] state) { listeners.forEach(l -> l.changed(state)); }
    }
    static final class Voice implements AutoCloseable {
        volatile boolean talking, closed;
        Socket socket; TargetDataLine mic; SourceDataLine speaker;
        Voice(String host,int port,String key,Consumer<String> status) throws Exception {
            try {
                socket=new Socket(); socket.connect(new InetSocketAddress(host,port),5000);
                new DataOutputStream(socket.getOutputStream()).writeUTF(key);
                mic=AudioSystem.getTargetDataLine(FORMAT); mic.open(FORMAT,6400); mic.start();
                speaker=AudioSystem.getSourceDataLine(FORMAT); speaker.open(FORMAT,6400); speaker.start();
                background(() -> {
                    try { byte[] b=new byte[640]; int used=0;
                        while(!closed) {
                            int n=mic.read(b,used,b.length-used); if(n<=0) continue; used+=n;
                            if(used==b.length) { if(talking) socket.getOutputStream().write(b); used=0; }
                        }
                    } catch(Exception e) { if(!closed) status.accept("語音傳送中斷"); close(); }
                });
                background(() -> {
                    try { byte[] b=new byte[640]; DataInputStream in=new DataInputStream(socket.getInputStream());
                        while(!closed) { in.readFully(b); speaker.write(b,0,b.length); }
                    } catch(Exception e) { if(!closed) status.accept("語音接收中斷"); close(); }
                });
            } catch(Exception e) { close(); throw e; }
        }
        public synchronized void close() {
            if(closed) return; closed=true; talking=false;
            if(socket!=null) try {socket.close();} catch(IOException ignored) {}
            if(mic!=null) {mic.stop();mic.close();} if(speaker!=null) {speaker.stop();speaker.close();}
        }
    }
    static final class DigitModel extends SpinnerNumberModel {
        DigitModel(){super(0,0,9,1);}
        public Object getNextValue(){return (getNumber().intValue()+1)%10;}
        public Object getPreviousValue(){return (getNumber().intValue()+9)%10;}
    }
    static final class DigitWheel extends JPanel {
        final DigitModel model=new DigitModel();final JLabel number=new JLabel("0",SwingConstants.CENTER);
        final JButton up=new JButton("▲"),down=new JButton("▼");
        DigitWheel(){
            super(new BorderLayout(0,3));setOpaque(false);setPreferredSize(new Dimension(65,112));
            number.setFont(new Font(Font.MONOSPACED,Font.BOLD,32));number.setOpaque(true);number.setBackground(new Color(230,234,228));number.setForeground(new Color(25,32,35));
            up.setPreferredSize(new Dimension(65,28));down.setPreferredSize(new Dimension(65,28));up.setFocusable(true);down.setFocusable(true);
            up.setToolTipText("增加一位，9 循環到 0");down.setToolTipText("減少一位，0 循環到 9");
            up.addActionListener(e->model.setValue(model.getNextValue()));down.addActionListener(e->model.setValue(model.getPreviousValue()));
            model.addChangeListener(e->number.setText(model.getValue().toString()));
            add(up,BorderLayout.NORTH);add(number,BorderLayout.CENTER);add(down,BorderLayout.SOUTH);
        }
        Object getValue(){return model.getValue();}
        public void setEnabled(boolean enabled){super.setEnabled(enabled);if(up!=null){up.setEnabled(enabled);down.setEnabled(enabled);number.setEnabled(enabled);}}
    }
    static final class ExplosionOverlay extends JPanel {
        long started; final javax.swing.Timer animation; boolean active,success;
        final String successTitle="恭喜通關！",successMessage="全部模組解除，雙人合作成功！";
        final JButton back=new JButton("再玩一次 · 返回房間");Runnable onReplay=()->{};
        ExplosionOverlay(){
            setOpaque(false);setLayout(new GridBagLayout());back.setVisible(false);GridBagConstraints c=new GridBagConstraints();c.weighty=1;c.anchor=GridBagConstraints.SOUTH;c.insets=new Insets(0,0,75,0);add(back,c);
            back.addActionListener(e->{back.setEnabled(false);back.setText("正在返回房間…");onReplay.run();});
            animation=new javax.swing.Timer(25,e->{if(System.nanoTime()-started>2_000_000_000L){animationStop();back.setVisible(true);}repaint();});setVisible(false);
        }
        void animationStop(){if(animation!=null)animation.stop();}
        void playSuccess(){play();success=true;back.setVisible(true);repaint();}
        void play(){success=false;started=System.nanoTime();active=true;back.setEnabled(true);back.setText("再玩一次 · 返回房間");back.setVisible(false);setVisible(true);animation.restart();requestFocusInWindow();}
        protected void paintComponent(Graphics graphics){
            Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            float t=Math.min(1,(System.nanoTime()-started)/2_000_000_000f);int w=getWidth(),h=getHeight(),cx=w/2,cy=h/2;
            if(success){
                g.setColor(new Color(8,24,26,242));g.fillRect(0,0,w,h);
                Color[] colors={new Color(255,212,109),new Color(116,226,181),new Color(115,195,240)};
                for(int j=0;j<45;j++){int x=(j*197+37)%Math.max(1,w),y=(int)((j*83+180*t)%Math.max(1,h));g.setColor(colors[j%3]);g.fillRoundRect(x,y,5+j%5,12,3,3);}
                g.setColor(new Color(61,156,126));g.setStroke(new BasicStroke(4));g.drawOval(cx-46,cy-140,92,92);
                g.setColor(new Color(146,245,191));g.setStroke(new BasicStroke(7,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.drawPolyline(new int[]{cx-23,cx-5,cx+26},new int[]{cy-94,cy-77,cy-111},3);
                g.setFont(new Font(Font.DIALOG,Font.BOLD,48));g.setColor(new Color(255,222,145));g.drawString(successTitle,cx-g.getFontMetrics().stringWidth(successTitle)/2,cy+4);
                g.setFont(new Font(Font.DIALOG,Font.PLAIN,21));g.setColor(new Color(214,239,227));g.drawString(successMessage,cx-g.getFontMetrics().stringWidth(successMessage)/2,cy+48);
                g.dispose();return;
            }
            g.setColor(new Color(10,5,4,(int)(190+55*t)));g.fillRect(0,0,w,h);
            if(t<.85f){
                int radius=(int)(60+Math.sin(Math.min(1,t*2)*Math.PI/2)*Math.min(w,h)*.53);
                for(int i=5;i>=0;i--){g.setColor(new Color(255,65+i*24,12,Math.max(0,(int)((1-t)*90))));int r=radius*(i+2)/7;g.fillOval(cx-r,cy-r,2*r,2*r);}
                for(int i=0;i<36;i++){double a=i*Math.PI*2/36;int d=(int)(radius*(.5+(i%7)/10.));int x=cx+(int)(Math.cos(a)*d),y=cy+(int)(Math.sin(a)*d);g.setColor(new Color(255,180,65,(int)((1-t)*230)));g.fillOval(x,y,5+i%8,5+i%8);}
            }
            if(t>.35f){g.setColor(new Color(255,104,65));g.setFont(new Font(Font.DIALOG,Font.BOLD,50));String title="拆彈失敗";g.drawString(title,cx-g.getFontMetrics().stringWidth(title)/2,cy-10);g.setColor(new Color(235,211,192));g.setFont(new Font(Font.DIALOG,Font.PLAIN,20));String text="裝置已爆炸 · 本局結束";g.drawString(text,cx-g.getFontMetrics().stringWidth(text)/2,cy+38);}
            g.dispose();
        }
    }
    static class HardwareButton extends JButton {
        int shape; Color tint;
        boolean wasPressed; long feedbackUntil;
        final javax.swing.Timer releaseFeedback;
        HardwareButton(String text,Color tint,int shape){
            super(text);this.tint=tint;this.shape=shape;setContentAreaFilled(false);setBorderPainted(false);setFocusPainted(false);setForeground(Color.WHITE);setPreferredSize(new Dimension(110,65));
            releaseFeedback=new javax.swing.Timer(170,e->repaint());releaseFeedback.setRepeats(false);
            getModel().addChangeListener(e->{
                boolean pressed=getModel().isPressed()&&getModel().isArmed();
                if(pressed) {wasPressed=true;feedbackUntil=System.nanoTime()+170_000_000L;}
                else if(wasPressed){wasPressed=false;feedbackUntil=System.nanoTime()+170_000_000L;releaseFeedback.restart();}
                repaint();
            });
        }
        boolean depressed(){return (getModel().isPressed()&&getModel().isArmed())||System.nanoTime()<feedbackUntil;}
        void face(Graphics2D g,int x,int y){
            if(shape==1)g.fillOval(x-25,y,50,50);
            else if(shape==2)g.fillRoundRect(x-26,y,52,50,8,8);
            else g.fillPolygon(new int[]{x,x-30,x+30},new int[]{y,y+52,y+52},3);
        }
        protected void paintComponent(Graphics graphics){
            Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();g.setColor(new Color(10,12,16));g.fillRoundRect(4,7,w-8,h-10,18,18);
            if(shape==0){
                g.setColor(isEnabled()?tint:tint.darker().darker());g.setStroke(new BasicStroke(10,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                boolean cut=getText().contains("已剪");int x=w/2;
                if(cut){g.drawLine(x,20,x-5,h/2-13);g.drawLine(x+6,h/2+13,x,h-24);}else g.draw(new java.awt.geom.CubicCurve2D.Float(x,20,x-18,h/3,x+18,h*2/3,x,h-24));
                g.setColor(new Color(170,180,185));g.fillRoundRect(x-9,7,18,15,4,4);g.fillRoundRect(x-9,h-26,18,15,4,4);
                g.setColor(Color.WHITE);g.setFont(new Font(Font.DIALOG,Font.BOLD,12));g.drawString(getText(),7,h-2);g.dispose();return;
            }
            boolean down=depressed();int y=down?14:5;
            g.setColor(new Color(0,0,0,180));face(g,w/2,17);
            g.setColor(tint.darker().darker());face(g,w/2,12);
            g.setColor(down?tint.darker():(isEnabled()?tint:tint.darker().darker()));face(g,w/2,y);
            if(down){g.setColor(new Color(255,240,185));g.setStroke(new BasicStroke(3));g.drawRoundRect(7,8,w-14,h-16,16,16);}
            else {g.setColor(new Color(255,255,255,95));g.setStroke(new BasicStroke(3));g.drawLine(w/2-14,13,w/2+14,13);}
            g.translate(0,down?8:0);super.paintComponent(g);g.dispose();
        }
    }
    static class DevicePanel extends JPanel {
        DevicePanel(){super(new BorderLayout(18,12));setOpaque(false);}
        protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setPaint(new GradientPaint(0,0,new Color(57,65,73),getWidth(),getHeight(),new Color(18,23,29)));g.fillRoundRect(0,0,getWidth(),getHeight(),32,32);g.setColor(new Color(120,131,141));g.drawRoundRect(2,2,getWidth()-5,getHeight()-5,32,32);for(int x:new int[]{12,getWidth()-20})for(int y:new int[]{12,getHeight()-20}){g.fillOval(x,y,8,8);g.setColor(Color.BLACK);g.drawLine(x+2,y+4,x+6,y+4);g.setColor(new Color(120,131,141));}g.dispose();super.paintComponent(graphics);}
    }
    static class Scene extends JPanel {
        final boolean home;
        Scene(boolean home){super(new GridBagLayout());this.home=home;setBackground(new Color(15,22,29));}
        protected void paintComponent(Graphics graphics){
            super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();g.setPaint(new GradientPaint(0,0,new Color(14,24,32),w,h,new Color(42,58,61)));g.fillRect(0,0,w,h);
            g.setColor(new Color(117,167,165,12));for(int x=0;x<w;x+=48)g.drawLine(x,0,x,h);for(int y=0;y<h;y+=48)g.drawLine(0,y,w,y);
            if(home){
                java.awt.image.BufferedImage fog=new java.awt.image.BufferedImage(400,300,java.awt.image.BufferedImage.TYPE_INT_RGB);Graphics2D b=fog.createGraphics();b.setColor(new Color(22,34,42));b.fillRect(0,0,400,300);b.rotate(-.18,200,150);b.setColor(new Color(72,86,85));b.fillRoundRect(60,60,280,190,20,20);b.setColor(new Color(153,57,46));b.fillRoundRect(145,75,110,30,6,6);b.setStroke(new BasicStroke(8));for(int i=0;i<5;i++){b.setColor(new Color(120+i*15,100,60));b.drawLine(90+i*30,125,95+i*30,220);}b.dispose();float[] kernel=new float[225];Arrays.fill(kernel,1f/225);java.awt.image.BufferedImage blur=new java.awt.image.ConvolveOp(new java.awt.image.Kernel(15,15,kernel),java.awt.image.ConvolveOp.EDGE_NO_OP,null).filter(fog,null);g.drawImage(blur,0,0,w,h,null);g.setColor(new Color(6,15,24,155));g.fillRect(0,0,w,h);
            }else{
                int y=h*3/4;g.setPaint(new GradientPaint(0,y,new Color(105,76,52),0,h,new Color(45,31,26)));g.fillRect(0,y,w,h-y);g.setColor(new Color(205,162,112,25));for(int k=0;k<12;k++)g.drawLine(0,y+k*19,w,y+k*19+8);
                g.setColor(new Color(0,0,0,65));g.fillOval(w/2-430,y-35,860,100);
            }g.dispose();
        }
    }
    static JPanel moduleBox(String title,JComponent content){JPanel p=new JPanel(new BorderLayout(8,8));p.setBackground(new Color(23,30,35));p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(84,102,107)),BorderFactory.createEmptyBorder(12,12,12,12)));JLabel label=new JLabel(title);label.setForeground(new Color(169,205,203));label.setFont(new Font(Font.DIALOG,Font.BOLD,15));p.add(label,BorderLayout.NORTH);p.add(content,BorderLayout.CENTER);return p;}
    static final class ObservationPanel extends JPanel {
        final JLabel serial=new JLabel("— — — —"),lamp=new JLabel("等待開始");
        ObservationPanel(){
            super(new GridLayout(1,2,16,0));setOpaque(false);
            serial.setFont(new Font(Font.MONOSPACED,Font.BOLD,36));serial.setForeground(new Color(245,241,215));
            lamp.setFont(new Font(Font.DIALOG,Font.BOLD,28));lamp.setForeground(Color.WHITE);lamp.setIconTextGap(14);
            add(moduleBox("機器序號 · 由左至右讀出",serial));add(moduleBox("警示燈 · 依此顏色查手冊",lamp));
        }
        void update(String number,int color){
            serial.setText(number);String name=new String[]{"紅燈","藍燈","綠燈"}[color];
            Color tint=new Color[]{new Color(255,85,80),new Color(85,165,255),new Color(80,225,130)}[color];
            lamp.setText(name);lamp.setIcon(new Icon(){
                public int getIconWidth(){return 42;}public int getIconHeight(){return 42;}
                public void paintIcon(Component c,Graphics graphics,int x,int y){
                    Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(tint.darker().darker());g.fillOval(x,y,42,42);g.setColor(tint);g.fillOval(x+5,y+5,32,32);
                    g.setColor(new Color(255,255,255,170));g.fillOval(x+12,y+9,10,7);g.dispose();
                }
            });lamp.getAccessibleContext().setAccessibleName("警示燈："+name);
        }
    }
    static final class Client {
        JFrame frame=new JFrame("失控說明書 — 雙人合作拆彈");
        JTextField host=new JTextField("127.0.0.1",12), port=new JTextField("5000",5), room=new JTextField("BOMB01",8);
        JButton connect=new JButton("連線／加入房間"), start=new JButton("開始／再玩一次"), voiceButton=new JButton("開啟麥克風");
        boolean voiceConnecting;
        JComboBox<String> difficultyChoice=new JComboBox<>(new String[]{"簡單模式 · 新手練習", "進階模式 · 原版挑戰"});
        JLabel roundTime=new JLabel("倒數時間：5 分 30 秒");
        JLabel roleLabel=new JLabel("尚未連線"), timer=new JLabel("05:30"), stateLabel=new JLabel("等待玩家");
        ObservationPanel observations=new ObservationPanel();
        JTextArea log=new JTextArea(6,60); JTextField password=new JTextField(8);
        JButton confirm=new JButton("確認密碼"); JButton[] wires=new JButton[5], buttons=new JButton[5];
        JLabel counts=new JLabel("密碼剩餘 3 次｜按鈕剩餘 3 次"), modules=new JLabel("電線 □　密碼 □　按鈕 □");
        CardLayout cards=new CardLayout(); JPanel center=new JPanel(cards);
        volatile Socket socket; volatile PrintWriter out; volatile Voice voice; int role=-1,slot=-1;boolean ready=false,updatingLobby=false; long lastLobbyRevision=-1;
        String voiceKey, connectedHost; int connectedPort; volatile boolean disposed;
        JButton clearRole=new JButton("取消選角 / 釋放角色"),chooseDefuser=new JButton("選擇拆彈員 · 操作裝置"),chooseCommander=new JButton("選擇指揮員 · 閱讀說明書"),replay=new JButton("返回等待房間 / 再玩一次");
        JLabel lobbyTitle=new JLabel("等待房間"),lobbyPlayers=new JLabel("等待玩家加入"),lobbyHint=new JLabel("雙方選好不同角色，再各自按開始");
        final String[] manualPages={"倒數開始後解鎖說明書","倒數開始後解鎖說明書","倒數開始後解鎖說明書"};Runnable refreshManual=()->{};
        GameModel model=new GameModel(); boolean playing;ExplosionOverlay explosion=new ExplosionOverlay();
        CardLayout screens=new CardLayout();JPanel root=new JPanel(screens);JLabel homeMessage=new JLabel("加入後自由選角，雙方按開始才倒數");DigitWheel[] wheelControls;
        final ExecutorService commands=Executors.newSingleThreadExecutor(r -> {Thread t=new Thread(r);t.setDaemon(true);return t;});
        void show() {
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setGlassPane(explosion);explosion.onReplay=()->send("REMATCH"); frame.setSize(1180,900);frame.setMinimumSize(new Dimension(960,740)); frame.setLocationRelativeTo(null);
            JPanel top=new JPanel(); for(Component c:new Component[]{new JLabel("主機"),host,new JLabel("Port"),port,new JLabel("房號"),room,connect}) top.add(c);
            JPanel status=new JPanel(new FlowLayout(FlowLayout.CENTER,16,8));status.setBackground(new Color(17,25,32));
            for(Component c:new Component[]{roleLabel,stateLabel,modules}){c.setForeground(new Color(210,228,230));status.add(c);}
            counts.setForeground(new Color(210,228,230));
            JPanel bomb=new DevicePanel(); bomb.setBorder(BorderFactory.createEmptyBorder(22,24,22,24)); bomb.add(observations,BorderLayout.NORTH);
            JPanel wirePanel=new JPanel(new GridLayout(1,5,8,8)); JPanel buttonPanel=new JPanel(new GridLayout(1,5,8,8));
            Color[] colors={new Color(240,120,120),new Color(140,180,255),new Color(255,225,90),new Color(130,220,140),Color.WHITE};
            for(int i=0;i<5;i++) { final int n=i;
                wires[i]=new HardwareButton("第 "+(i+1)+" 條",colors[i],0); wires[i].setBackground(colors[i]); wires[i].addActionListener(e -> send("ACTION|0|"+n)); wirePanel.add(wires[i]);
                buttons[i]=new HardwareButton(COLORS[i],colors[i],1+i%3); buttons[i].setBackground(colors[i]); buttons[i].addActionListener(e -> send("ACTION|2|"+n)); buttonPanel.add(buttons[i]);
            }
            wirePanel.setPreferredSize(new Dimension(275,335));
            JPanel pw=new JPanel(new BorderLayout(8,12));JPanel wheelRow=new JPanel(new GridLayout(1,4,8,0));wheelRow.setOpaque(false);DigitWheel[] wheels=new DigitWheel[4];wheelControls=wheels;for(int j=0;j<4;j++){wheels[j]=new DigitWheel();wheels[j].setFont(new Font(Font.MONOSPACED,Font.BOLD,32));wheels[j].setPreferredSize(new Dimension(65,112));wheelRow.add(wheels[j]);}pw.add(wheelRow,BorderLayout.CENTER);pw.add(confirm,BorderLayout.SOUTH);confirm.setPreferredSize(new Dimension(100,36));confirm.addActionListener(e->{String code="";for(DigitWheel wheel:wheels)code+=wheel.getValue();password.setText(code);});
            
            JPanel rightModules=new JPanel(new GridLayout(2,1,0,14));rightModules.setOpaque(false);pw.setPreferredSize(new Dimension(365,130));
            rightModules.add(moduleBox("02 / 密碼鎖 · 調整四位數後確認",pw));rightModules.add(moduleBox("03 / 按鈕 · 輸入三顆後判定",buttonPanel));
            JPanel body=new JPanel(new BorderLayout(16,0));body.setOpaque(false);body.add(moduleBox("01 / 電線 · 左至右 1–5",wirePanel),BorderLayout.WEST);body.add(rightModules,BorderLayout.CENTER);bomb.add(body,BorderLayout.CENTER);

            confirm.addActionListener(e -> {String code="";for(DigitWheel wheel:wheels)code+=wheel.getValue();send("ACTION|1|"+code);}); password.addActionListener(e -> confirm.doClick());
            JPanel book=new JPanel(new BorderLayout(12,12));book.setBackground(new Color(86,53,34));book.setBorder(BorderFactory.createEmptyBorder(18,26,18,26));
            JTextArea page=new JTextArea();page.setEditable(false);page.setLineWrap(true);page.setWrapStyleWord(true);page.setFont(new Font(Font.SERIF,Font.PLAIN,19));page.setBackground(new Color(246,233,200));page.setForeground(new Color(56,40,28));page.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,12,0,0,new Color(191,165,119)),BorderFactory.createEmptyBorder(24,30,24,30)));
            String[] pages=manualPages;
            int[] index={0};JLabel pageNumber=new JLabel("1 / 3",SwingConstants.CENTER);pageNumber.setForeground(new Color(246,233,200));JButton prev=new JButton("← 上一頁"),next=new JButton("下一頁 →");
            Runnable turn=()->{page.setText(pages[index[0]]);page.setCaretPosition(0);pageNumber.setText((index[0]+1)+" / 3");prev.setEnabled(index[0]>0);next.setEnabled(index[0]<2);};refreshManual=()->{index[0]=0;turn.run();};prev.addActionListener(e->{index[0]--;turn.run();});next.addActionListener(e->{index[0]++;turn.run();});turn.run();
            JPanel navigation=new JPanel(new BorderLayout());navigation.setOpaque(false);navigation.add(prev,BorderLayout.WEST);navigation.add(pageNumber,BorderLayout.CENTER);navigation.add(next,BorderLayout.EAST);book.add(new JScrollPane(page),BorderLayout.CENTER);book.add(navigation,BorderLayout.SOUTH);
            
            JPanel cube=new JPanel(new BorderLayout());cube.setOpaque(false);cube.setPreferredSize(new Dimension(760,600));
            JPanel depth=new JPanel(){protected void paintComponent(Graphics g){g.setColor(new Color(92,109,113));g.fillPolygon(new int[]{0,30,getWidth(),getWidth()-30},new int[]{getHeight(),0,0,getHeight()},4);g.setColor(new Color(145,160,160));g.drawLine(30,1,getWidth()-1,1);}};depth.setOpaque(false);depth.setPreferredSize(new Dimension(800,28));cube.add(depth,BorderLayout.NORTH);cube.add(bomb,BorderLayout.CENTER);
            JPanel assembly=new JPanel(new BorderLayout(0,12));assembly.setOpaque(false);JPanel countdown=new JPanel(new FlowLayout(FlowLayout.CENTER,12,0));countdown.setOpaque(false);countdown.add(timer);assembly.add(countdown,BorderLayout.NORTH);assembly.add(cube,BorderLayout.CENTER);
            Scene table=new Scene(false);table.setPreferredSize(new Dimension(930,760));table.add(assembly);JScrollPane stageScroll=new JScrollPane(table);stageScroll.setBorder(null);
            center.add(stageScroll,"bomb");center.add(book,"manual");center.add(new JLabel("請先選角並等待雙方開始",SwingConstants.CENTER),"wait");cards.show(center,"wait");
            JPanel controls=new JPanel(); for(Component c:new Component[]{replay,voiceButton}) controls.add(c);
            log.setEditable(false);log.setRows(2);log.setBackground(new Color(17,25,32));log.setForeground(new Color(175,197,199));
            controls.setBackground(new Color(26,37,44));controls.add(counts);JPanel bottom=new JPanel(new BorderLayout());bottom.add(controls,BorderLayout.NORTH);bottom.add(new JScrollPane(log),BorderLayout.CENTER);
            JPanel main=new JPanel(new BorderLayout());main.add(status,BorderLayout.NORTH);main.add(center,BorderLayout.CENTER);main.add(bottom,BorderLayout.SOUTH);
            Scene home=new Scene(true);JPanel card=new JPanel();card.setLayout(new BoxLayout(card,BoxLayout.Y_AXIS));card.setBackground(new Color(22,33,43));card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(96,136,140)),BorderFactory.createEmptyBorder(32,38,32,38)));
            JLabel title=new JLabel("失控說明書");title.setFont(new Font(Font.DIALOG,Font.BOLD,38));title.setForeground(new Color(235,235,218));JLabel subtitle=new JLabel("B O M B   P R O T O C O L  /  雙人協作");subtitle.setForeground(new Color(132,181,181));
            JLabel roomTitle=new JLabel("房間號碼");roomTitle.setForeground(Color.WHITE);room.setFont(new Font(Font.MONOSPACED,Font.BOLD,26));room.setMaximumSize(new Dimension(420,48));room.setPreferredSize(new Dimension(420,48));
            JPanel network=new JPanel(new FlowLayout());network.setOpaque(false);for(Component c:new Component[]{new JLabel("主機"),host,new JLabel("Port"),port}){if(c instanceof JLabel)c.setForeground(Color.LIGHT_GRAY);network.add(c);}
            connect.setText("建立 / 加入房間 →");connect.setMaximumSize(new Dimension(420,45));connect.setPreferredSize(new Dimension(420,45));homeMessage.setForeground(new Color(167,191,194));
            for(Component c:new Component[]{title,subtitle,Box.createVerticalStrut(28),roomTitle,Box.createVerticalStrut(8),room,Box.createVerticalStrut(16),connect,Box.createVerticalStrut(14),homeMessage,Box.createVerticalStrut(16),network}){if(c instanceof JComponent)((JComponent)c).setAlignmentX(Component.CENTER_ALIGNMENT);card.add(c);}home.add(card);
            root.add(home,"home");root.add(main,"game");frame.setContentPane(root);screens.show(root,"home");
            Scene lobbyScene=new Scene(true);JPanel lobbyCard=new JPanel();lobbyCard.setLayout(new BoxLayout(lobbyCard,BoxLayout.Y_AXIS));lobbyCard.setBackground(new Color(22,33,43));lobbyCard.setBorder(BorderFactory.createEmptyBorder(32,42,32,42));
            lobbyTitle.setFont(new Font(Font.DIALOG,Font.BOLD,30));
            for(Component c:new Component[]{lobbyTitle,Box.createVerticalStrut(20),lobbyPlayers,Box.createVerticalStrut(20),chooseDefuser,Box.createVerticalStrut(10),chooseCommander,Box.createVerticalStrut(10),clearRole,Box.createVerticalStrut(22),difficultyChoice,Box.createVerticalStrut(12),roundTime,Box.createVerticalStrut(12),start,Box.createVerticalStrut(18),lobbyHint}){if(c instanceof JLabel)c.setForeground(new Color(220,233,232));if(c instanceof JComponent)((JComponent)c).setAlignmentX(Component.CENTER_ALIGNMENT);lobbyCard.add(c);}
            chooseDefuser.setMaximumSize(new Dimension(480,45));chooseCommander.setMaximumSize(new Dimension(480,45));start.setMaximumSize(new Dimension(480,45));lobbyScene.add(lobbyCard);center.add(lobbyScene,"lobby");
            difficultyChoice.setMaximumSize(new Dimension(480,36));
            difficultyChoice.addActionListener(e->{
                if(!updatingLobby && slot>=0 && difficultyChoice.isEnabled()){
                    send("MODE|"+(difficultyChoice.getSelectedIndex()==0?"EASY":"ADVANCED"));
                }
            });
            clearRole.addActionListener(e->send("ROLE_SELECT|-1"));chooseDefuser.addActionListener(e->send("ROLE_SELECT|0"));chooseCommander.addActionListener(e->send("ROLE_SELECT|1"));

            connect.addActionListener(e -> connect());start.addActionListener(e->send("READY|"+(ready?0:1)));replay.addActionListener(e->send("REMATCH"));
            voiceButton.addActionListener(e -> enableVoice());start.setEnabled(false);
            javax.swing.Timer voiceStatus=new javax.swing.Timer(500,e->refreshVoiceButton());voiceStatus.start();
            frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){voiceStatus.stop();}});
            frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){disposed=true;explosion.animationStop();disconnect();}});
            timer.setFont(new Font(Font.MONOSPACED,Font.BOLD,44));timer.setHorizontalAlignment(SwingConstants.CENTER);timer.setOpaque(true);timer.setBackground(new Color(15,18,22));timer.setForeground(new Color(255,75,65));timer.setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
            new javax.swing.Timer(500,e->{timer.setForeground(playing&&System.currentTimeMillis()%1000<500?new Color(255,55,45):new Color(130,50,45));}).start();
            for(Component c:bomb.getComponents())if(c instanceof JLabel)c.setForeground(new Color(224,231,235));wirePanel.setOpaque(false);buttonPanel.setOpaque(false);pw.setOpaque(false);
            model.subscribe(this::render);frame.setVisible(true);
        }
        void note(String message){ SwingUtilities.invokeLater(() -> {homeMessage.setText(message);log.append(message+"\n");log.setCaretPosition(log.getDocument().getLength());}); }
        void send(String s){ PrintWriter w=out;if(w!=null)commands.execute(() -> {synchronized(w){w.println(s);}}); }
        void connect() {
            final String h=host.getText().trim(),r=room.getText().trim(); final int p;
            try { p=Integer.parseInt(port.getText().trim());if(p<1||p>65534)throw new NumberFormatException(); } catch(NumberFormatException e){note("Port 請輸入 1～65534");return;}
            connect.setEnabled(false);
            background(() -> {
                try {
                    Socket s=new Socket();socket=s;s.connect(new InetSocketAddress(h,p),5000);s.setTcpNoDelay(true);
                    if(disposed){s.close();return;}
                    connectedHost=h;connectedPort=p;out=writer(s);out.println("JOIN|"+r);
                    BufferedReader in=reader(s);String line;
                    while((line=in.readLine())!=null){final String msg=line;SwingUtilities.invokeLater(() -> receive(msg));}
                }catch(Exception e){note("連線結束："+e.getMessage());}
                finally{disconnect();SwingUtilities.invokeLater(() -> {role=-1;slot=-1;ready=false;playing=false;lockManual();explosion.animationStop();explosion.setVisible(false);start.setEnabled(false);connect.setEnabled(true);refreshVoiceButton();roleLabel.setText("已離線");screens.show(root,"home");});}
            });
        }
        void receive(String line) {
            String[] a=line.split("\\|",-1);
            switch(a[0]) {
                case "WELCOME" -> {screens.show(root,"game");slot=Integer.parseInt(a[1]);lastLobbyRevision=-1;role=-1;ready=false;voiceKey=a[2];lockManual();cards.show(center,"lobby");start.setEnabled(false);}
                case "LOBBY" -> updateLobby(a);
                case "GAME_BEGIN" -> {role=Integer.parseInt(a[1]);playing=true;ready=false;counts.setVisible(true);modules.setVisible(true);explosion.animationStop();explosion.setVisible(false);cards.show(center,role==0?"bomb":"manual");roleLabel.setText(role==0?"拆彈員：描述畫面並操作":"指揮員：查閱規則並口頭指揮");start.setEnabled(false);}
                case "MANUAL" -> {if(playing&&role==1&&a.length==4){for(int j=0;j<3;j++)manualPages[j]=new String(Base64.getDecoder().decode(a[j+1]),StandardCharsets.UTF_8);refreshManual.run();}}
                case "PANEL" -> {
                    observations.update(a[1],Integer.parseInt(a[2]));password.setText("");
                    Color[] palette={new Color(240,120,120),new Color(140,180,255),new Color(255,225,90),new Color(130,220,140),Color.WHITE};
                    for(int j=0;j<5;j++){int color=a[3].charAt(j)-'0',shape=a[4].charAt(j)-'0';
                        HardwareButton wire=(HardwareButton)wires[j],button=(HardwareButton)buttons[j];wire.tint=palette[color];wire.setToolTipText("第 "+(j+1)+" 條 · "+COLORS[color]+"色");
                        button.shape=shape;button.setText((j+1)+" "+COLORS[j]);button.setToolTipText("第 "+(j+1)+" 顆 · "+COLORS[j]+"色 · "+new String[]{"","圓形","正方形","三角形"}[shape]);wire.repaint();button.repaint();}
                    for(DigitWheel wheel:wheelControls)wheel.model.setValue(0);
                }
                case "EFFECT" -> {if(a.length>1){if(a[1].equals("EXPLOSION"))explosion.play();else if(a[1].equals("SUCCESS"))explosion.playSuccess();}}
                case "STATE" -> model.update(a);
                case "NOTICE","ERROR" -> {note(a[1]);if(a[0].equals("ERROR")&&slot<0)disconnect();}
                default -> {}
            }
        }
        void lockManual(){Arrays.fill(manualPages,"倒數開始後解鎖說明書");refreshManual.run();}
        void updateLobby(String[] a){
            if(slot<0 || a.length<9)return;
            if(a.length>9){
                long revision;
                try{revision=Long.parseLong(a[9]);}catch(NumberFormatException ex){return;}
                if(revision<=lastLobbyRevision)return;
                lastLobbyRevision=revision;
            }
            int[] roles={Integer.parseInt(a[2]),Integer.parseInt(a[4])};boolean[] flags={a[3].equals("1"),a[5].equals("1")};
            role=roles[slot];ready=flags[slot];int other=roles[1-slot];boolean waiting=a[7].equals("WAITING");
            lobbyTitle.setText("房間 / "+a[1]);String[] labels=new String[2];for(int i=0;i<2;i++)labels[i]=(i==slot?"你":"隊友")+"："+(roles[i]==-2?"尚未加入":roles[i]==-1?"尚未選角":roles[i]==0?"拆彈員":"指揮員")+(flags[i]?" · 已準備":"");
            lobbyPlayers.setText("<html>"+labels[0]+"<br><br>"+labels[1]+"</html>");
            clearRole.setEnabled(waiting&&role>=0);chooseDefuser.setEnabled(waiting&&other!=0);chooseCommander.setEnabled(waiting&&other!=1);
            chooseDefuser.setText(role==0?"✓ 已選擇拆彈員":"選擇拆彈員 · 操作裝置");chooseCommander.setText(role==1?"✓ 已選擇指揮員":"選擇指揮員 · 閱讀說明書");
            start.setEnabled(waiting&&roles[0]>=0&&roles[1]>=0&&roles[0]!=roles[1]);start.setText(ready?"已準備 · 點此取消":"開始遊戲");
            updatingLobby=true;
            try {
                difficultyChoice.setSelectedIndex("EASY".equals(a[8])?0:1);
                difficultyChoice.setEnabled(waiting);
            } finally { updatingLobby=false; }
            roundTime.setText("倒數時間：5 分 30 秒");
            lobbyHint.setText(ready?"等待隊友按開始，雙方準備後立即倒數":"選角或模式變更時，雙方都需重新按開始");
            roleLabel.setText(role<0?"尚未選擇角色":role==0?"已選擇拆彈員":"已選擇指揮員");
            counts.setVisible(!waiting);modules.setVisible(!waiting);if(waiting){playing=false;lockManual();explosion.animationStop();explosion.setVisible(false);cards.show(center,"lobby");}
        }
        void render(String[] a) {
            playing=a[1].equals("PLAYING");int seconds=Integer.parseInt(a[2]);timer.setText(String.format("%02d:%02d",seconds/60,seconds%60));
            stateLabel.setText(switch(a[1]){case "PLAYING"->"拆彈進行中";case "WON"->"恭喜通關！";case "LOST"->"本局失敗";default->"等待開始";});
            counts.setText("密碼剩餘 "+(3-Integer.parseInt(a[3]))+" 次｜按鈕剩餘 "+(3-Integer.parseInt(a[4]))+" 次｜按鈕進度 "+a[7]+" / 3");
            modules.setText("電線 "+mark(a[5],0)+"　密碼 "+mark(a[5],1)+"　按鈕 "+mark(a[5],2));
            for(int i=0;i<5;i++){wires[i].setEnabled(role==0&&playing&&a[5].charAt(0)=='0'&&a[6].charAt(i)=='0');wires[i].setText(a[6].charAt(i)=='1'?"第 "+(i+1)+" 條已剪":"第 "+(i+1)+" 條");buttons[i].setEnabled(role==0&&playing&&a[5].charAt(2)=='0');}
            confirm.setEnabled(role==0&&playing&&a[5].charAt(1)=='0');password.setEnabled(confirm.isEnabled());if(wheelControls!=null)for(DigitWheel wheel:wheelControls)wheel.setEnabled(confirm.isEnabled());replay.setEnabled(!playing&&!a[1].equals("WAITING"));
        }
        String mark(String flags,int i){return flags.charAt(i)=='1'?"✓":"□";}
        void enableVoice() {
            if(slot<0||socket==null){note("請先加入房間");return;}
            if(voiceConnecting)return;
            Voice current=voice;
            if(current!=null&&!current.closed){current.talking=!current.talking;refreshVoiceButton();return;}
            voiceConnecting=true;refreshVoiceButton();
            final Socket session=socket;final String h=connectedHost,key=voiceKey;final int p=connectedPort+1;
            background(() -> {try{
                Voice v=new Voice(h,p,key,this::note);
                SwingUtilities.invokeLater(() -> {
                    voiceConnecting=false;
                    if(disposed||socket!=session||v.closed){v.close();refreshVoiceButton();return;}
                    voice=v;v.talking=true;refreshVoiceButton();note("麥克風已開啟，直接說話即可；再按一次可靜音，仍可聽見隊友。");
                });
            }catch(Exception e){note("無法啟用語音，請確認麥克風權限及音效裝置："+e.getMessage());SwingUtilities.invokeLater(() -> {voiceConnecting=false;refreshVoiceButton();});}});
        }
        void refreshVoiceButton(){
            Voice v=voice;
            voiceButton.setEnabled(!voiceConnecting&&socket!=null&&slot>=0);
            voiceButton.setText(voiceConnecting?"正在開啟麥克風…":v==null||v.closed?"開啟麥克風":v.talking?"麥克風：開 · 點此靜音":"麥克風：靜音 · 點此開啟");
            voiceButton.setToolTipText("開啟後直接說話；靜音只停止傳送，仍可聽見隊友。建議戴耳機。");
        }
        void disconnect(){out=null;Socket s=socket;socket=null;if(s!=null)try{s.close();}catch(IOException ignored){}Voice v=voice;voice=null;if(v!=null)v.close();}
    }
}
