/** Run with java CoreTest after compiling both source files. */
public class CoreTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static BombProtocol.Room fresh(){
        BombProtocol.Room r=new BombProtocol.Room("test");r.phase=BombProtocol.Phase.PLAYING;
        r.required[0]=true;r.danger=2;r.password="2098";r.sequence=new int[]{1,2,2};
        r.deadline=System.nanoTime()+100_000_000_000L;return r;
    }
    public static void main(String[] args){
        var r=fresh();var wire=new BombProtocol.WireRule();
        wire.apply(r,"1");check(r.phase==BombProtocol.Phase.PLAYING&&!r.done[0]&&r.cut[1],"inert wire");
        wire.apply(r,"0");check(r.done[0],"safe wire");
        r=fresh();wire.apply(r,"2");check(r.phase==BombProtocol.Phase.LOST,"danger wire");
        var pw=new BombProtocol.PasswordRule();r=fresh();pw.apply(r,"x");check(r.passwordErrors==0,"format");
        pw.apply(r,"0000");pw.apply(r,"0000");check(r.phase==BombProtocol.Phase.PLAYING,"two password mistakes");
        pw.apply(r,"0000");check(r.phase==BombProtocol.Phase.LOST,"third password mistake");
        r=fresh();pw.apply(r,"2098");check(r.done[1],"password solve");
        var button=new BombProtocol.ButtonRule();r=fresh();
        for(int attempt=0;attempt<3;attempt++){
            String first=button.apply(r,"0");check(r.progress==1&&r.buttonErrors==attempt&&!first.contains("錯"),"no first-press verdict");
            button.apply(r,"0");check(r.progress==2&&r.buttonErrors==attempt,"no second-press verdict");
            button.apply(r,"0");check(r.progress==0&&r.buttonErrors==attempt+1&&r.passwordErrors==0,"one mistake per full group");
            check(r.phase==(attempt==2?BombProtocol.Phase.LOST:BombProtocol.Phase.PLAYING),"third failed group explodes");
        }
        r=fresh();for(String value:new String[]{"1","2","2"})button.apply(r,value);check(r.done[2],"button solve");
        r=fresh();r.deadline=System.nanoTime()-1;r.tick();check(r.phase==BombProtocol.Phase.LOST,"timeout");
        r=fresh();r.done[0]=r.done[1]=true;r.progress=2;r.buttonInput[0]=1;r.buttonInput[1]=2;
        var peer=new BombProtocol.Peer(new BombProtocol.Server(5000),new java.net.Socket());
        peer.role=0;r.players[0]=peer;r.action(peer,"2","2");check(r.phase==BombProtocol.Phase.WON,"all modules win");
        r=fresh();var stranger=new BombProtocol.Peer(new BombProtocol.Server(5000),new java.net.Socket());
        r.action(stranger,"0","2");check(r.phase==BombProtocol.Phase.PLAYING&&!r.cut[2],"reject unauthorized");
        r=fresh();var output=new java.io.StringWriter();var listener=new BombProtocol.Peer(new BombProtocol.Server(5000),new java.net.Socket());listener.out=new java.io.PrintWriter(output,true);r.players[1]=listener;
        r.deadline=System.nanoTime()-1;r.tick();check(output.toString().contains("EFFECT|EXPLOSION"),"timeout sends explosion");
        r=fresh();r.players[1]=listener;output.getBuffer().setLength(0);wire.apply(r,"2");check(output.toString().contains("EFFECT|EXPLOSION"),"danger wire sends explosion");
        System.out.println("PASS: wire, password, button, independent budgets, timeout, win, authorization");
    }
}
