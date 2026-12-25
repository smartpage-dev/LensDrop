package app.lensdrop.transfer;

import android.content.ContentResolver;
import android.content.Context;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import static android.provider.DocumentsContract.Document.*;

/** Explicit persisted read-only SAF grant. Never requests broad filesystem access. */
final class DirectFolder {
    static final String PREFIX="saf:";
    static final String AUTHORITY="com.android.externalstorage.documents";
    private static final String[] FIELDS={COLUMN_DOCUMENT_ID,COLUMN_DISPLAY_NAME,COLUMN_MIME_TYPE,COLUMN_SIZE,COLUMN_LAST_MODIFIED};
    static boolean direct(String version){return version!=null&&version.startsWith(PREFIX);}
    static Uri tree(String version){if(!direct(version))throw new IllegalArgumentException("Direct folder not configured");return Uri.parse(version.substring(PREFIX.length()));}
    static String folder(Uri uri){if(uri==null||!"content".equals(uri.getScheme())||!AUTHORITY.equals(uri.getAuthority())||!DocumentsContract.isTreeUri(uri))throw new IllegalArgumentException("Use the Android internal-storage folder picker.");return DirectFolderRules.relative(DocumentsContract.getTreeDocumentId(uri));}
    static boolean document(Uri uri){return uri!=null&&AUTHORITY.equals(uri.getAuthority())&&DocumentsContract.isTreeUri(uri)&&uri.getPathSegments().contains("document");}
    static void granted(Context context,Uri uri){for(UriPermission p:context.getContentResolver().getPersistedUriPermissions())if(p.isReadPermission()&&p.getUri().equals(uri))return;throw new SecurityException("Direct folder read permission lost. Stop transfers, then grant the same folder again.");}
    static final class Item{final String uri,name;final long size,modified;Item(String uri,String name,long size,long modified){this.uri=uri;this.name=name;this.size=size;this.modified=modified;}}
    interface Consumer{void accept(Item item);}
    static long list(Context context,Uri tree,Consumer consumer){
        granted(context,tree);String treeId=DocumentsContract.getTreeDocumentId(tree);folder(tree);
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,treeId);long count=0;
        try(Cursor c=context.getContentResolver().query(children,FIELDS,null,null,null)){
            if(c==null)throw new IllegalStateException("Direct folder provider unavailable; no baseline accepted.");
            while(c.moveToNext()){
                String id=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if(MIME_TYPE_DIR.equals(mime)||!DirectFolderRules.child(treeId,id)||!DirectFolderRules.jpeg(name))continue;
                // Exclude existing incomplete JPEGs at baseline too; unknown metadata is not safe for new upload.
                long size=c.isNull(3)?0:c.getLong(3),modified=c.isNull(4)?0:c.getLong(4);
                consumer.accept(new Item(DocumentsContract.buildDocumentUriUsingTree(tree,id).toString(),name,size,modified));count++;
            }
        }return count;
    }
    static android.graphics.Bitmap thumbnail(Context context,Uri uri,int px)throws java.io.IOException{
        if(app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(uri.toString()))return app.lensdrop.transfer.usb.UsbDeliverySource.thumbnail(context,new Config(context).get("scope"),uri.toString(),px);
        try{return context.getContentResolver().loadThumbnail(uri,new android.util.Size(px,px),null);}
        catch(java.io.IOException|RuntimeException e){if(!document(uri))throw e;}
        android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(java.io.InputStream in=context.getContentResolver().openInputStream(uri)){if(in==null)return null;android.graphics.BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0)return null;
        o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>px&&o.inSampleSize<1073741824)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;
        try(java.io.InputStream in=context.getContentResolver().openInputStream(uri)){return in==null?null:android.graphics.BitmapFactory.decodeStream(in,null,o);}
    }
    static Item read(Context context,Uri doc){
        if(!document(doc))return null;
        String treeId=DocumentsContract.getTreeDocumentId(doc),id=DocumentsContract.getDocumentId(doc);
        if(!DirectFolderRules.child(treeId,id))return null;
        Uri tree=DocumentsContract.buildTreeDocumentUri(AUTHORITY,treeId);granted(context,tree);
        try(Cursor c=context.getContentResolver().query(doc,FIELDS,null,null,null)){
            if(c==null||!c.moveToFirst()||!id.equals(c.getString(0))||!DirectFolderRules.jpeg(c.getString(1))||MIME_TYPE_DIR.equals(c.getString(2)))return null;
            return new Item(doc.toString(),c.getString(1),c.isNull(3)?0:c.getLong(3),c.isNull(4)?0:c.getLong(4));
        }
    }
}
