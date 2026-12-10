package app.lensdrop.transfer.usb;

final class UsbLiveWorkTest {
    static int assertions;
    static void check(boolean v,String msg){assertions++;if(!v)throw new AssertionError(msg);}
    static boolean live(boolean armed,boolean drain,boolean abort,boolean closing,int pending,long now){return UsbLiveWork.allowed(true,false,true,true,true,armed,drain,abort,closing,pending,false,false,1000,now);}
    public static void main(String[] args)throws Exception{
        check(live(true,false,false,false,0,2000),"armed quiet session admits work without stop");
        check(!live(true,false,false,false,0,1999),"settling window");
        check(!live(false,false,false,false,0,5000),"before arm");
        check(!live(true,false,false,false,1,5000),"one pending blocks media");
        check(!live(true,false,false,false,6,5000),"burst blocks media");
        check(!live(true,true,false,false,0,5000),"drain first");
        check(!live(true,false,true,false,0,5000),"abort");
        check(!live(true,false,false,true,0,5000),"closing");
        check(!live(true,false,false,false,0,999),"invalid elapsed order");
        check(UsbLiveWork.allowed(true,false,true,false,false,false,false,true,false,0,false,false,0,0),"idle after interrupted session can resume local work");
        check(!UsbLiveWork.allowed(true,false,true,true,false,false,false,false,false,0,false,false,0,0),"exclusive recovery/export blocks media");
        check(!UsbLiveWork.allowed(true,false,true,false,false,false,false,false,false,0,true,false,0,0),"USB permission/reconnect blocks media");
        check(!UsbLiveWork.allowed(true,false,true,false,false,false,false,false,false,0,false,true,0,0),"previous owner blocks media");
        check(!UsbLiveWork.allowed(false,false,true,true,true,true,false,false,false,0,false,false,1000,3000),"background");
        check(!UsbLiveWork.allowed(true,true,true,true,true,true,false,false,false,0,false,false,1000,3000),"destroyed");
        check(!UsbLiveWork.allowed(true,false,false,true,true,true,false,false,false,0,false,false,1000,3000),"event changed");
        long r=UsbLiveWork.WRITE_RESERVE, n=CopyVerifier.LIMIT, budget=4*n, free=CopyVerifier.RESERVE+2*n+8192;
        check(UsbLiveWork.fits(budget-n-r,budget,free,n,r),"both bounded writers fit exactly");
        check(!UsbLiveWork.fits(budget-n-r+1,budget,free,n,r),"budget reserve");
        check(!UsbLiveWork.fits(0,budget,free-1,n,r),"device free reserve");
        check(!UsbLiveWork.fits(0,budget,free,n,-1),"invalid reserve");
        check(UsbLiveWork.fits(budget-n,budget,CopyVerifier.RESERVE+n,n,0),"solo writer unchanged");
        // Exercise real immutable store and outbox while simulating the capture window.
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("usb-live-work-");
        try{
            BetaCaptureStore st=new BetaCaptureStore(dir.resolve("private").toFile(),"event-a",BetaCaptureStoreTest::sync);
            java.io.File original=BetaCaptureStoreTest.jpeg(st.masters,0x123456);
            BetaOutputPolicy profile=new BetaOutputPolicy(BetaOutputPolicy.Mode.OPTIMIZED,new OutputProfile("delivery",800,85,0),null);
            BetaCaptureStore.Capture c=st.commit(java.util.UUID.randomUUID().toString(),"USB","live.jpg",original,JpegStructure.scan(original),profile);
            BetaUploadStore out=new BetaUploadStore(st);check(out.admit(c),"explicit selection admitted during session");
            check(!out.outputReady(c),"derivative still needed");
            final boolean[] cameraQuiet={true};
            JpegStructure.Check guard=()->{if(!cameraQuiet[0])throw new java.io.IOException("simulated camera preemption");};
            try{st.process(c,source->(dst,p,w,h,g)->{int q=BetaCaptureStoreTest.encode(source).encode(dst,p,w,h,g);cameraQuiet[0]=false;g.check();return q;},guard,r);throw new AssertionError("expected deferral");}catch(java.io.IOException expected){check(expected.getMessage().contains("preemption"),"new capture interrupts preparation at guard");}
            check(st.state(c).equals("OUTPUT_PENDING")&&!out.outputReady(c),"yield is not output failure or ready");
            check(CopyVerifier.rawHash(original,c.bytes).equals(c.hash),"master untouched");
            check(out.read(c).state==BetaUploadStore.State.QUEUED,"durable intent retained");
            cameraQuiet[0]=true;check(live(true,false,false,false,0,2500),"camera still armed, quiet again");
            st.process(c,BetaCaptureStoreTest::encode,guard,r);check(out.outputReady(c),"delivery output ready before finish");
            BetaUploadStore.Asset asset=out.asset(c,guard);check(!asset.file.equals(original),"no master fallback");
            check(out.begin(c,asset),"durable dispatch before network");
            // Simulate a local pause with possible partial server progress: do not fail/cancel/rekey.
            BetaCaptureStore reopened=new BetaCaptureStore(st.global,st.scope,BetaCaptureStoreTest::sync);BetaUploadStore resumed=new BetaUploadStore(reopened);
            check(resumed.read(c).state==BetaUploadStore.State.DISPATCHED&&resumed.read(c).hash.equals(asset.hash),"dispatch survives yield/restart");
            check(resumed.begin(c,asset),"same payload retry while camera armed");
            resumed.receipt(c,asset,java.util.UUID.randomUUID().toString());check(resumed.read(c).state==BetaUploadStore.State.UPLOADED,"simulated verified receipt without stopping camera");
        }finally{try(java.util.stream.Stream<java.nio.file.Path> paths=java.nio.file.Files.walk(dir)){paths.sorted(java.util.Comparator.reverseOrder()).forEach(p->{try{java.nio.file.Files.deleteIfExists(p);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});}}
        System.out.println("PASS USB live scheduling policy and host store/outbox simulation: "+assertions+" assertions");
    }
}
