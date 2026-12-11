package app.lensdrop.transfer;
/** A single process-wide lane; print registration requests yield at photo chunk boundaries. */
final class TransferLane {
 private static boolean busy;private static int registering;
 static synchronized boolean enter(){if(busy||registering>0)return false;busy=true;return true;}
 static synchronized void requestRegistration(){registering++;}
 static synchronized void endRegistration(){if(registering>0)registering--;}
 static synchronized boolean registrationWaiting(){return registering>0;}
 static synchronized boolean enterRegistration(){if(busy||registering==0)return false;busy=true;return true;}
 static synchronized void leave(){busy=false;}
}
