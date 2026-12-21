package android.os;
public class Handler {
 public Handler(Looper unused){}
 public boolean post(Runnable r){r.run();return true;}
}
