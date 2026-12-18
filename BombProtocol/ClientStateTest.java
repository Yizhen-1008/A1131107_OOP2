import javax.swing.*;

/** Exercises the client message flow without opening a visible window. */
public class ClientStateTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var c=new BombProtocol.Client();
            try{
                c.receive("WELCOME|0|test");
                c.receive("LOBBY|test|0|0|1|0|330|WAITING|EASY");
                check(!c.counts.isVisible()&&!c.modules.isVisible(),"lobby hides round indicators");
                c.receive("GAME_BEGIN|0|330");
                check(c.counts.isVisible()&&c.modules.isVisible(),"game shows remaining attempts and module status");
                c.receive("LOBBY|test|0|0|1|0|330|WAITING|EASY");
                check(!c.counts.isVisible()&&!c.modules.isVisible(),"replay hides round indicators");
                c.receive("GAME_BEGIN|1|330");
                check(c.counts.isVisible()&&c.modules.isVisible(),"commander also sees round indicators");
            }finally{c.frame.dispose();c.commands.shutdownNow();}
        });
        System.out.println("PASS: client lobby, start, replay and commander status visibility");
    }
}
