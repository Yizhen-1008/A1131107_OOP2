import java.io.*; import java.net.*;
public class ModeSyncRegressionTest {
 static void check(boolean x,String m){if(!x)throw new AssertionError(m);}
 public static void main(String[] z)throws Exception{
  var server=new BombProtocol.Server(5000);var room=new BombProtocol.Room("SYNC");
  var a=new BombProtocol.Peer(server,new Socket());var b=new BombProtocol.Peer(server,new Socket());
  var sa=new StringWriter();var sb=new StringWriter();
  a.out=new PrintWriter(sa,true);b.out=new PrintWriter(sb,true);
  a.room=b.room=room;a.slot=0;b.slot=1;room.players[0]=a;room.players[1]=b;
  room.choose(a,"0");room.choose(b,"1");
  room.selectDifficulty(a,"ADVANCED");room.selectDifficulty(b,"EASY");
  check(room.difficulty==BombProtocol.Difficulty.EASY,"mode selection");
  room.ready(a,true);
  check(room.difficulty==BombProtocol.Difficulty.EASY,"ready must not change mode");
  check(sa.toString().contains("|EASY|")&&sb.toString().contains("|EASY|"),"both clients see EASY");
  room.ready(b,true);
  check(room.phase==BombProtocol.Phase.PLAYING,"both ready start");
  check(room.difficulty==BombProtocol.Difficulty.EASY,"start preserves EASY");
  System.out.println("PASS: both peers receive EASY; ready/start do not revert mode");
 }
}