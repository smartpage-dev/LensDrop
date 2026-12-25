package app.lensdrop.transfer;
import android.app.*;import android.webkit.*;import org.json.JSONObject;import java.io.*;import java.nio.charset.StandardCharsets;
final class GuestQrDialog {
    static WebView view(Activity a,String scope,String path)throws Exception {
        String url=TicketProtocol.guestUrl(scope.split("\\|",-1)[0],path);String script;
        try(InputStream in=a.getAssets().open("qr.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);script=new String(out.toByteArray(),StandardCharsets.UTF_8);}
        WebView v=new WebView(a);v.getSettings().setJavaScriptEnabled(true);v.getSettings().setAllowFileAccess(false);v.getSettings().setAllowContentAccess(false);v.getSettings().setBlockNetworkLoads(true);v.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,String u){return true;}});
        v.loadDataWithBaseURL("https://lensdrop.invalid/","<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{margin:8px}svg{width:min(100%,90vh);height:auto}</style><div id='qr'></div><script>"+script+"</script><script>document.getElementById('qr').innerHTML=LensDropQR.toSvg("+JSONObject.quote(url)+");</script>","text/html","UTF-8",null);
        return v;
    }
    static void show(Activity a,String scope,String label,String path)throws Exception {
        show(a,scope,label,path,false);
    }
    static void show(Activity a,String scope,String label,String path,boolean early)throws Exception {
        WebView v=view(a,scope,path);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(label+" · Guest QR").setView(v).setMessage(early?"Stable local guest link. Cloud registration, photo upload and event release may still be pending.":"Last verified private link. Photos may require Admin release; saved link availability can change.").setPositiveButton("Close",null).create();d.setOnDismissListener(x->{v.stopLoading();v.destroy();});d.show();v.setMinimumHeight(LuceUi.dp(a,280));
    }
}
