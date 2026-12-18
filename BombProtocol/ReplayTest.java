import java.io.*;import java.net.*;import javax.swing.*;
public class ReplayTest{
 static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
 public static void main(String[] args)throws Exception{
  var r=new BombProtocol.Room("REPLAY");var server=new BombProtocol.Server(5000);
  var a=new BombProtocol.Peer(server,new Socket());var b=new BombProtocol.Peer(server,new Socket());
  var output=new StringWriter();a.out=new PrintWriter(output,true);b.out=new PrintWriter(new StringWriter(),true);r.players[0]=a;r.players[1]=b;a.role=0;b.role=1;
  r.ready(a,true);r.ready(b,true);check(r.remaining()>=329&&r.remaining()<=330,"starts at 5:30");
  r.deadline=System.nanoTime()-1;r.tick();check(r.phase==BombProtocol.Phase.LOST&&output.toString().contains("EFFECT|EXPLOSION"),"timeout explodes");
  output.getBuffer().setLength(0);r.rematch(a);check(r.phase==BombProtocol.Phase.WAITING&&!a.ready&&!b.ready,"replay returns both to waiting");
  check(output.toString().contains("STATE|WAITING|330|")&&!output.toString().contains("GAME_BEGIN|"),"waiting timer reset, no automatic restart");
  r.ready(a,true);check(r.phase==BombProtocol.Phase.WAITING,"one player cannot restart alone");r.ready(b,true);check(r.phase==BombProtocol.Phase.PLAYING&&r.remaining()>=329,"both restart at 5:30");
  SwingUtilities.invokeAndWait(()->{
   var overlay=new BombProtocol.ExplosionOverlay();int[] requests={0};overlay.onReplay=()->requests[0]++;overlay.play();overlay.back.setVisible(true);overlay.back.doClick(0);
   check(requests[0]==1&&overlay.isVisible()&&!overlay.back.isEnabled(),"replay sends room request without exposing previous game");overlay.animationStop();overlay.setVisible(false);
  });
  System.out.println("PASS: 330-second start/restart, explosion, return to lobby, dual-ready replay, overlay waits for room acknowledgement");
 }
}
