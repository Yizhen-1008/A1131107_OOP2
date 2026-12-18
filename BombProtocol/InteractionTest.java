import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
/** Headless checks for cyclic digits and physical-button feedback. */
public class InteractionTest {
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
    static int[] pixels(BombProtocol.HardwareButton b){BufferedImage image=new BufferedImage(110,100,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();b.paint(g);g.dispose();return image.getRGB(0,0,110,100,null,0,110);}
    public static void main(String[] args)throws Exception {
        BombProtocol.HardwareButton[] all=new BombProtocol.HardwareButton[3];
        SwingUtilities.invokeAndWait(()->{
            var wheel=new BombProtocol.DigitWheel();wheel.setSize(80,150);wheel.doLayout();
            check(wheel.up.getY()<wheel.number.getY()&&wheel.down.getY()>wheel.number.getY(),"arrows above and below digit");
            wheel.down.doClick(0);check(wheel.getValue().equals(9),"down arrow wraps");wheel.up.doClick(0);check(wheel.getValue().equals(0),"up arrow wraps");
            var overlay=new BombProtocol.ExplosionOverlay();overlay.setSize(800,600);overlay.play();overlay.started=System.nanoTime()-700_000_000L;
            var image=new BufferedImage(800,600,BufferedImage.TYPE_INT_RGB);Graphics2D effect=image.createGraphics();overlay.paint(effect);effect.dispose();check(image.getRGB(400,300)!=image.getRGB(0,0),"explosion visibly renders");overlay.animationStop();
            var digit=new BombProtocol.DigitModel();
            check(digit.getPreviousValue().equals(9),"0 down to 9");digit.setValue(9);check(digit.getNextValue().equals(0),"9 up to 0");
            for(int i=0;i<10;i++){digit.setValue(i);check(digit.getNextValue().equals((i+1)%10),"up "+i);check(digit.getPreviousValue().equals((i+9)%10),"down "+i);}
            for(int i=0;i<3;i++){
                var button=new BombProtocol.HardwareButton("test",Color.RED,i+1);all[i]=button;button.setSize(110,100);
                int[] normal=pixels(button);button.getModel().setArmed(true);button.getModel().setPressed(true);
                check(button.depressed(),"pressed");check(!java.util.Arrays.equals(normal,pixels(button)),"visible change for shape "+i);
                button.getModel().setPressed(false);button.getModel().setArmed(false);check(button.depressed(),"brief release feedback");
            }
        });
        Thread.sleep(260);
        SwingUtilities.invokeAndWait(()->{for(var button:all)check(!button.depressed(),"released appearance restored");});
        System.out.println("PASS: digit wrapping, three pressed shapes, release feedback and restore");
    }
}
