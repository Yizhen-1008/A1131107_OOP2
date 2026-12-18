import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class EasyModeTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        var r=new BombProtocol.Room("easy");var server=new BombProtocol.Server(5000);
        var a=new BombProtocol.Peer(server,new Socket());var b=new BombProtocol.Peer(server,new Socket());
        var ao=new StringWriter();var bo=new StringWriter();a.out=new PrintWriter(ao,true);b.out=new PrintWriter(bo,true);
        check(r.difficulty==BombProtocol.Difficulty.EASY,"new rooms default to easy");
        r.players[0]=a;r.players[1]=b;r.choose(a,"0");r.choose(b,"1");r.selectDifficulty(a,"ADVANCED");r.ready(a,true);
        r.selectDifficulty(new BombProtocol.Peer(server,new Socket()),"EASY");
        check(r.difficulty==BombProtocol.Difficulty.ADVANCED,"reject outsider");
        r.selectDifficulty(a,"EASY");check(!a.ready&&!b.ready,"mode clears readiness");
        check(ao.toString().contains("|WAITING|EASY")&&bo.toString().contains("|WAITING|EASY"),"mode synchronized");
        r.selectDifficulty(a,"INVALID");check(r.difficulty==BombProtocol.Difficulty.EASY,"invalid mode rejected");
        check(!bo.toString().contains("MANUAL|"),"manual locked before start");
        r.ready(a,true);r.ready(b,true);
        r.selectDifficulty(a,"ADVANCED");check(r.difficulty==BombProtocol.Difficulty.EASY,"mode locked during play");
        String page=Base64.getEncoder().encodeToString(BombProtocol.EASY_MANUAL[0].getBytes(StandardCharsets.UTF_8));
        check(bo.toString().contains(page)&&!ao.toString().contains("MANUAL|")&&!bo.toString().contains("PANEL|"),"easy manual and role separation");
        int target=0;while(!r.required[target])target++;
        for(int i=0;i<5;i++)if(i!=target)r.action(a,"0",""+i);
        check(r.phase==BombProtocol.Phase.PLAYING&&!r.done[0],"wrong cuts are safe");
        r.action(a,"0",""+target);r.action(a,"1",r.password);
        for(int i:r.sequence)r.action(a,"2",""+i);
        check(r.phase==BombProtocol.Phase.WON,"easy round wins");
        r.rematch(a);check(r.difficulty==BombProtocol.Difficulty.EASY,"mode retained on replay");
        r.selectDifficulty(b,"ADVANCED");r.ready(a,true);r.ready(b,true);
        check(r.danger>=0&&r.phase==BombProtocol.Phase.PLAYING,"advanced restored on replay");
        r.difficulty=BombProtocol.Difficulty.EASY;r.serial=1200;
        int[][] sequences={{0,1,2},{1,2,3},{3,2,0}};
        for(int config=0;config<3125;config++){
            int n=config,expected=-1;
            for(int i=0;i<5;i++){r.wireColors[i]=n%5;n/=5;if(r.wireColors[i]==0&&expected<0)expected=i;}
            if(expected<0)expected=0;
            for(int lamp=0;lamp<3;lamp++){
                r.lamp=lamp;BombProtocol.derivePuzzle(r);int total=0;for(boolean required:r.required)if(required)total++;
                check(total==1&&r.required[expected]&&r.danger==-1,"single safe target");
                check(r.password.equals("0021")&&Arrays.equals(r.sequence,sequences[lamp]),"reverse password and lamp lookup");
            }
        }
        System.out.println("PASS: easy mode lifecycle, synchronization, authorization, manual separation, win, replay and 9375 configurations");
    }
}
