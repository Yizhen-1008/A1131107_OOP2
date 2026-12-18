ㄌimport java.io.*;import java.net.*;import javax.swing.*;import java.awt.*;import java.awt.image.*;
public class SuccessTest {
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
 public static void main(String[] args)throws Exception{
  var r=CoreTest.fresh();r.done[0]=r.done[1]=true;var server=new BombProtocol.Server(5000);
  var a=new BombProtocol.Peer(server,new Socket());var b=new BombProtocol.Peer(server,new Socket());a.role=0;b.role=1;r.players[0]=a;r.players[1]=b;
  var first=new StringWriter();var second=new StringWriter();a.out=new PrintWriter(first,true);b.out=new PrintWriter(second,true);
  for(String x:new String[]{"1","2","2"})r.action(a,"2",x);
  check(r.phase==BombProtocol.Phase.WON,"last module completes game");
  check(first.toString().contains("EFFECT|SUCCESS")&&second.toString().contains("EFFECT|SUCCESS"),"both see success");
  check(!first.toString().contains("EFFECT|EXPLOSION"),"success never explodes");
  r.rematch(a);check(r.phase==BombProtocol.Phase.WAITING&&!a.ready&&!b.ready,"success replay returns to room");
  SwingUtilities.invokeAndWait(()->{var overlay=new BombProtocol.ExplosionOverlay();overlay.setSize(800,600);overlay.playSuccess();
   check(overlay.success&&overlay.isVisible()&&overlay.back.isVisible(),"success result and replay visible");
   check(overlay.successTitle.equals("恭喜通關！"),"congratulations title");
   BufferedImage image=new BufferedImage(800,600,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();overlay.paint(g);g.dispose();
   int base=image.getRGB(10,10),different=0;for(int y=140;y<360;y++)for(int x=300;x<500;x++)if(image.getRGB(x,y)!=base)different++;check(different>500,"success art rendered");overlay.animationStop();
   overlay.play();check(!overlay.success,"next failure resets success mode");overlay.animationStop();
  });
  System.out.println("PASS: both-player congratulations, success result rendering, replay to room and failure-mode reset");
 }
}
