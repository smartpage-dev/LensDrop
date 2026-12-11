package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Separate event-scoped upload outbox. Auto admission is atomic with the capture record;
 * manual admission is one durable record per explicitly selected capture. No legacy queue mutation. */
final class BetaUploadStore {
    private static final Object LOCK=new Object();
    enum State { LOCAL_ONLY, QUEUED, DISPATCHED, RETRY, BLOCKED, UPLOADED, CANCELLED }
    static final class Job {
        final State state;final String hash,photo,error;final long bytes,next;
        Job(State state,String hash,long bytes,String photo,long next,String error)throws IOException {
            if(!(hash.equals("-")&&bytes==0||hash.matches("[a-f0-9]{64}")&&bytes>0&&bytes<=CopyVerifier.LIMIT)||next<0||!(photo.equals("-")||photo.matches("[a-f0-9-]{36}"))||!error.matches("[a-z0-9_\\-]{1,100}"))throw new IOException("Invalid upload state");
            if((state==State.LOCAL_ONLY||state==State.CANCELLED||state==State.QUEUED)&&!hash.equals("-"))throw new IOException("Unexpected dispatch identity");
            if((state==State.DISPATCHED||state==State.RETRY||state==State.UPLOADED)&&hash.equals("-"))throw new IOException("Missing dispatch identity");
            if((state==State.UPLOADED)!=!photo.equals("-"))throw new IOException("Invalid receipt state");
            this.state=state;this.hash=hash;this.bytes=bytes;this.photo=photo;this.next=next;this.error=error;
        }
        boolean attempted(){return !hash.equals("-");}
        String line(){return String.join("\t","1",state.name(),hash,Long.toString(bytes),photo,Long.toString(next),error)+"\n";}
    }
    static final class Asset {final File file;final String hash;final long bytes;Asset(File f,String h,long n){file=f;hash=h;bytes=n;}}
    final BetaCaptureStore captures;
    BetaUploadStore(BetaCaptureStore captures){this.captures=captures;}
    private File path(BetaCaptureStore.Capture c){if(!captures.scope.equals(c.scope))throw new IllegalArgumentException("Wrong event");return new File(captures.records,c.id+".upload");}
    private static Job plain(State s)throws IOException{return new Job(s,"-",0,"-",0,"none");}
    Job read(BetaCaptureStore.Capture c)throws IOException {File f=path(c);if(!f.exists())return plain(c.autoUpload?State.QUEUED:State.LOCAL_ONLY);try{String[] x=BetaCaptureStore.read(f).split("\t",-1);if(x.length!=7||!x[0].equals("1"))throw new IOException("Invalid upload record");return new Job(State.valueOf(x[1]),x[2],Long.parseLong(x[3]),x[4],Long.parseLong(x[5]),x[6]);}catch(IllegalArgumentException e){throw new IOException("Invalid upload record",e);}}
    private void save(BetaCaptureStore.Capture c,Job j)throws IOException {captures.write(path(c),j.line(),true);}
    boolean admit(BetaCaptureStore.Capture c)throws IOException{synchronized(LOCK){if(!c.autoDelivery.isEmpty())return false;Job j=read(c);if(j.state!=State.LOCAL_ONLY&&j.state!=State.CANCELLED)return false;if(j.attempted())throw new IOException("Already dispatched");save(c,plain(State.QUEUED));return true;}}
    boolean cancel(BetaCaptureStore.Capture c)throws IOException{synchronized(LOCK){Job j=read(c);if(j.attempted()||!(j.state==State.QUEUED||j.state==State.BLOCKED))return false;save(c,plain(State.CANCELLED));return true;}}
    boolean retry(BetaCaptureStore.Capture c)throws IOException{synchronized(LOCK){Job j=read(c);if(j.state!=State.BLOCKED&&j.state!=State.RETRY)return false;save(c,new Job(j.attempted()?State.DISPATCHED:State.QUEUED,j.hash,j.bytes,"-",0,"none"));return true;}}
    boolean due(Job j,long now){return (j.state==State.QUEUED||j.state==State.DISPATCHED||j.state==State.RETRY)&&j.next<=now;}
    boolean outputReady(BetaCaptureStore.Capture c)throws IOException {return c.policy.mode==BetaOutputPolicy.Mode.ORIGINAL||new OutputStore(captures.derivatives).mayBeStored(c.hash,c.policy.delivery);}
    Asset asset(BetaCaptureStore.Capture c,JpegStructure.Check guard)throws IOException {
        guard.check();if(c.policy.mode==BetaOutputPolicy.Mode.ORIGINAL){File f=captures.original(c);if(!f.isFile()||Files.isSymbolicLink(f.toPath())||!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Original missing or changed");guard.check();return new Asset(f,c.hash,c.bytes);}
        OutputStore.Result r=captures.variant(c,c.policy.delivery,guard);return new Asset(r.file,r.hash,r.bytes);
    }
    boolean begin(BetaCaptureStore.Capture c,Asset a)throws IOException{synchronized(LOCK){Job j=read(c);if(!due(j,System.currentTimeMillis()))return false;if(j.attempted()&&(!j.hash.equals(a.hash)||j.bytes!=a.bytes)){save(c,new Job(State.BLOCKED,j.hash,j.bytes,"-",0,"immutable_dispatch_identity_changed"));return false;}save(c,new Job(State.DISPATCHED,a.hash,a.bytes,"-",0,"none"));return true;}}
    void fail(BetaCaptureStore.Capture c,boolean retry,long next,String error)throws IOException{synchronized(LOCK){Job j=read(c);if(!due(j,System.currentTimeMillis()))return;String safe=error==null?"unknown":error.replaceAll("[^a-z0-9_\\-]","_");if(safe.isEmpty())safe="unknown";safe=safe.substring(0,Math.min(100,safe.length()));save(c,new Job(retry&&j.attempted()?State.RETRY:retry?State.QUEUED:State.BLOCKED,j.hash,j.bytes,"-",next,safe));}}
    void receipt(BetaCaptureStore.Capture c,Asset a,String photo)throws IOException{synchronized(LOCK){Job j=read(c);if(!j.attempted()||!j.hash.equals(a.hash)||j.bytes!=a.bytes||!(j.state==State.DISPATCHED||j.state==State.RETRY))throw new IOException("Receipt identity mismatch");save(c,new Job(State.UPLOADED,j.hash,j.bytes,photo,0,"none"));}}
    String label(BetaCaptureStore.Capture c)throws IOException {Job j=read(c);if(j.state==State.QUEUED&&!outputReady(c))return "WAITING FOR DELIVERY OUTPUT";return j.state.name()+(j.state==State.BLOCKED||j.state==State.RETRY?" · "+j.error:"");}
}
