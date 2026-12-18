import java.util.*;
/** Golden examples and exhaustive five-wire configurations. */
public class AdvancedRuleTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static BombProtocol.Room puzzle(int serial,int lamp,int[] wires,int[] shapes){
        var r=new BombProtocol.Room("test");r.difficulty=BombProtocol.Difficulty.ADVANCED;r.serial=serial;r.lamp=lamp;r.wireColors=wires;r.buttonShapes=shapes;BombProtocol.derivePuzzle(r);
        r.phase=BombProtocol.Phase.PLAYING;r.deadline=System.nanoTime()+100_000_000_000L;return r;
    }
    static void golden(int serial,int lamp,int[] wires,int[] shapes,String password,int[] required,int[] sequence){
        var r=puzzle(serial,lamp,wires,shapes);check(r.password.equals(password),"password "+r.password);
        boolean[] expected=new boolean[5];for(int i:required)expected[i]=true;
        check(Arrays.equals(r.required,expected),"required wires");check(Arrays.equals(r.sequence,sequence),"button sequence "+Arrays.toString(r.sequence));
    }
    public static void main(String[] args){
        golden(1987,0,new int[]{0,2,2,1,4},new int[]{3,3,1,2,1},"5399",new int[]{2,3},new int[]{1,1,1});
        golden(9029,2,new int[]{0,3,3,2,4},new int[]{2,1,2,1,2},"6152",new int[]{0},new int[]{1,2,0});
        golden(1112,1,new int[]{2,2,0,4,4},new int[]{3,3,3,3,3},"1424",new int[]{2},new int[]{4,4,4});
        golden(1234,2,new int[]{4,4,1,2,3},new int[]{3,2,1,2,3},"5347",new int[]{0},new int[]{2,4,0});
        // Green overrides red; blue at the already-required first position is deduplicated.
        var duplicate=puzzle(1987,0,new int[]{1,2,2,0,3},new int[]{1,1,1,1,1});
        check(duplicate.required[0]&&!duplicate.required[2],"green override");int requiredCount=0;for(boolean x:duplicate.required)if(x)requiredCount++;
        check(requiredCount==1,"duplicate target counts once");
        int one=0,two=0;
        var wireRule=new BombProtocol.WireRule();var buttonRule=new BombProtocol.ButtonRule();var pwRule=new BombProtocol.PasswordRule();
        for(int config=0;config<3125;config++)for(int lamp=0;lamp<3;lamp++){
            int n=config;int[] wires=new int[5],shapes=new int[5];
            for(int i=0;i<5;i++){wires[i]=n%5;n/=5;shapes[i]=1+(config+i+lamp)%3;}
            var r=puzzle(1000+config,lamp,wires,shapes);int targets=0;for(boolean x:r.required)if(x)targets++;
            check(targets==1||targets==2,"one or two targets");if(targets==1)one++;else two++;
            check(!r.required[r.danger],"danger disjoint");check(r.password.matches("[0-9]{4}"),"four decimal digits");
            for(int x:r.sequence)check(x>=0&&x<5,"button in range");
            String password=r.password;int[] sequence=r.sequence.clone();
            // Cut in reverse order, proving that no required order is hidden in the rules.
            int cut=0;
            for(int i=4;i>=0;i--)if(r.required[i]){wireRule.apply(r,""+i);cut++;check(r.done[0]==(cut==targets),"only complete after all targets");}
            BombProtocol.derivePuzzle(r);check(password.equals(r.password)&&Arrays.equals(sequence,r.sequence),"cuts cannot alter other answers");
            pwRule.apply(r,password);for(int x:sequence)buttonRule.apply(r,""+x);
            check(r.done[0]&&r.done[1]&&r.done[2]&&r.phase==BombProtocol.Phase.PLAYING,"all generated puzzles solvable");
        }
        check(one>0&&two>0,"both target counts generated");
        System.out.println("PASS: golden cross-module examples, green override, deduplication; 9375 solvable configurations (one="+one+", two="+two+")");
    }
}
