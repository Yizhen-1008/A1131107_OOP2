import java.io.*;
import java.net.*;
/** Server-side selection, readiness and pre-start information gating. */
public class LobbyTest {
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
    static int count(String text,String pattern){return text.split(java.util.regex.Pattern.quote(pattern),-1).length-1;}
    public static void main(String[] args)throws Exception {
        var server=new BombProtocol.Server(5000);var r=new BombProtocol.Room("LOBBY");
        var first=new BombProtocol.Peer(server,new Socket());var second=new BombProtocol.Peer(server,new Socket());
        var a=new StringWriter();var b=new StringWriter();first.out=new PrintWriter(a,true);second.out=new PrintWriter(b,true);
        first.room=second.room=r;first.slot=0;second.slot=1;r.players[0]=first;
        r.ready(first,true);check(r.phase==BombProtocol.Phase.WAITING,"alone cannot start");
        r.players[1]=second;r.lobby();check(first.role==-1&&second.role==-1,"no automatic roles");
        r.choose(first,"1");r.choose(second,"1");check(second.role==-1,"occupied role rejected");
        r.choose(second,"0");check(first.role==1&&second.role==0,"second entrant can operate");
        r.ready(first,true);check(first.ready&&!second.ready&&r.deadline==0,"one ready never starts countdown");
        check(!a.toString().contains("MANUAL|")&&!b.toString().contains("PANEL|"),"nothing revealed early");
        r.configure(second,"300");check(first.ready&&!second.ready&&r.duration==330,"legacy config cannot change fixed time");
        r.ready(first,true);r.ready(first,false);check(!first.ready,"cancel ready");
        Thread t1=new Thread(()->r.ready(first,true));Thread t2=new Thread(()->r.ready(second,true));t1.start();t2.start();t1.join();t2.join();
        check(r.phase==BombProtocol.Phase.PLAYING&&r.remaining()>=329,"two ready start authoritative clock");
        check(a.toString().contains("GAME_BEGIN|1|330")&&a.toString().contains("MANUAL|"),"commander gets steps on start");
        check(!a.toString().contains("PANEL|"),"commander does not get panel");
        check(b.toString().contains("GAME_BEGIN|0|330")&&b.toString().contains("PANEL|"),"second entrant gets panel");
        check(!b.toString().contains("MANUAL|"),"operator does not get manual");
        r.ready(second,true);check(count(b.toString(),"GAME_BEGIN|")==1,"repeated start cannot reset clock");
        r.choose(first,"0");check(first.role==1,"cannot switch midgame");
        int safe=0;while(!r.required[safe])safe++;r.action(first,"0",""+safe);check(!r.cut[safe],"commander cannot operate");
        r.action(second,"0",""+safe);check(r.cut[safe],"second entrant operator is authorized");
        r.end(BombProtocol.Phase.WON,"test finished");r.rematch(first);check(r.phase==BombProtocol.Phase.WAITING&&!first.ready&&!second.ready,"replay needs both ready again");
        r.choose(first,"0");check(first.role==1,"occupied role stays protected after replay");
        r.choose(first,"-1");r.choose(second,"1");r.choose(first,"0");check(first.role==0&&second.role==1,"roles can be released and swapped");
        r.leave(second);check(r.phase==BombProtocol.Phase.WAITING&&!first.ready&&r.players[1]==null,"disconnect clears ready");
        r.choose(first,"0");check(first.role==0,"role becomes available after player leaves");
        System.out.println("PASS: free role selection, role conflict, dual readiness, cancel, difficulty reset, delayed manual/panel, start once, role-based action, replay and disconnect");
    }
}
