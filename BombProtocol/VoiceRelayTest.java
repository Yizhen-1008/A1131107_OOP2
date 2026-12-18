import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Reproduces a teammate disconnect during a voice write, without audio hardware. */
public class VoiceRelayTest {
    public static void main(String[] args)throws Exception{
        var server=new BombProtocol.Server(5000);var room=new BombProtocol.Room("voice");
        var sender=new BombProtocol.Peer(server,new Socket());var other=new BombProtocol.Peer(server,new Socket());
        sender.room=other.room=room;sender.slot=0;other.slot=1;room.players[0]=sender;room.players[1]=other;
        server.sessions.put(sender.key,sender);
        var failed=new CountDownLatch(1);var closed=new CountDownLatch(1);var delivered=new CountDownLatch(1);var error=new AtomicReference<Throwable>();
        other.voice=new Socket(){public OutputStream getOutputStream()throws IOException{
            other.voice=null;failed.countDown();throw new IOException("teammate disconnected during write");
        }public void close(){closed.countDown();}};
        try(var listener=new ServerSocket(0);var client=new Socket("127.0.0.1",listener.getLocalPort())){
            var accepted=listener.accept();var relay=new Thread(()->{try{server.voice(accepted);}catch(Throwable t){error.set(t);}});
            relay.setDaemon(true);relay.start();
            var output=new DataOutputStream(client.getOutputStream());output.writeUTF(sender.key);output.write(new byte[640]);output.flush();
            if(!failed.await(3,TimeUnit.SECONDS))throw new AssertionError("disconnect path not reached");
            if(!closed.await(3,TimeUnit.SECONDS))throw new AssertionError("failed socket must close without dereferencing cleared peer voice",error.get());
            other.voice=new Socket(){public OutputStream getOutputStream(){return new OutputStream(){
                public void write(int b){}public void write(byte[] bytes){delivered.countDown();}
            };}};
            output.write(new byte[640]);output.flush();
            if(!delivered.await(3,TimeUnit.SECONDS))throw new AssertionError("voice relay must survive teammate reconnect",error.get());
            client.shutdownOutput();relay.join(3000);
            if(relay.isAlive()||error.get()!=null)throw new AssertionError("relay exits cleanly",error.get());
        }
        System.out.println("PASS: voice relay survives teammate disconnect and resumes delivery");
    }
}
