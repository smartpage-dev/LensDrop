package app.lensdrop.transfer.usb;

import java.io.IOException;
import java.util.*;

/** Bounded work, even if a camera exposes a cyclic or very large directory tree. */
final class ProbeEnumeration {
    static final int JPEG=0x3801, FOLDER=0x3001, MAX_OBJECTS=200, MAX_FOLDERS=32, MAX_CALLS=48;
    static final class Item {
        final int handle,storage,format,protection,thumbFormat,thumbWidth,thumbHeight,width,height,depth,parent,association,associationDesc,sequence; final long size,thumbSize; final String name,created,modified,keywords;
        Item(int handle,int storage,int format,long size,String name,String created,String modified){this(handle,storage,format,0,size,0,0,0,0,0,0,0,0,0,0,0,name,created,modified,"");}
        Item(int handle,int storage,int format,int protection,long size,int thumbFormat,long thumbSize,int thumbWidth,int thumbHeight,int width,int height,int depth,int parent,int association,int associationDesc,int sequence,String name,String created,String modified,String keywords){this.handle=handle;this.storage=storage;this.format=format;this.protection=protection;this.size=size;this.thumbFormat=thumbFormat;this.thumbSize=thumbSize;this.thumbWidth=thumbWidth;this.thumbHeight=thumbHeight;this.width=width;this.height=height;this.depth=depth;this.parent=parent;this.association=association;this.associationDesc=associationDesc;this.sequence=sequence;this.name=name;this.created=created;this.modified=modified;this.keywords=keywords;}
        boolean jpeg(){return format==JPEG&&association==0&&CopyVerifier.jpegName(name)&&size>=4&&size<=CopyVerifier.LIMIT&&width>=0&&height>=0;}
        boolean same(Item o){return o!=null&&handle==o.handle&&storage==o.storage&&format==o.format&&protection==o.protection&&size==o.size&&thumbFormat==o.thumbFormat&&thumbSize==o.thumbSize&&thumbWidth==o.thumbWidth&&thumbHeight==o.thumbHeight&&width==o.width&&height==o.height&&depth==o.depth&&parent==o.parent&&association==o.association&&associationDesc==o.associationDesc&&sequence==o.sequence&&Objects.equals(name,o.name)&&Objects.equals(created,o.created)&&Objects.equals(modified,o.modified)&&Objects.equals(keywords,o.keywords);}
        String evidence(){return String.format(Locale.ROOT,"handle=%08x storage=%08x format=%04x protection=%d size=%d dimensions=%dx%d depth=%d thumb=%04x/%d/%dx%d parent=%08x association=%04x desc=%08x sequence=%s",handle,storage,format,protection,size,width,height,depth,thumbFormat,thumbSize,thumbWidth,thumbHeight,parent,association,associationDesc,Integer.toUnsignedString(sequence));}
        @Override public String toString(){return String.format(Locale.ROOT,"0x%08x · %s · %d bytes · %dx%d",handle,name==null?"(unnamed)":name.replaceAll("[\\p{Cntrl}]","?"),size,width,height);}
    }
    interface Reader { int[] handles(int storage,int format,int parent)throws IOException; Item info(int handle)throws IOException; void check()throws IOException; }
    final Reader reader; final StringBuilder log; final LinkedHashMap<Integer,Item> photos=new LinkedHashMap<>();
    private final HashSet<Integer> visited=new HashSet<>(); private int calls,objects,folders; private boolean bounded; private final long deadline=System.nanoTime()+45_000_000_000L;
    ProbeEnumeration(Reader reader,StringBuilder log){this.reader=reader;this.log=log;}
    List<Item> scan(int[] storages)throws IOException{
        if(storages==null){log.append("\nStorage ID request failed (not empty)");return new ArrayList<>();}
        for(int i=0;i<Math.min(storages.length,4);i++){
            int storage=storages[i];log.append(String.format(Locale.ROOT,"\nStorage ID 0x%08x",storage));
            ArrayDeque<Integer> pending=new ArrayDeque<>();HashSet<Integer> queued=new HashSet<>();
            inspect(storage, JPEG,0,pending,queued);inspect(storage,0,0,pending,queued);inspect(storage,0,-1,pending,queued);
            while(!pending.isEmpty()&&!bounded){if(folders>=MAX_FOLDERS){bounded=true;break;}folders++;inspect(storage,0,pending.removeFirst(),pending,queued);}
        }
        if(storages.length>4)bounded=true;
        log.append("\nObject-info requests: ").append(objects).append("; handle requests: ").append(calls).append("; folders visited: ").append(folders).append("\nEligible JPEGs: ").append(photos.size());if(bounded)log.append(" (bounded subset; not a complete inventory)");return new ArrayList<>(photos.values());
    }
    private void inspect(int storage,int format,int parent,ArrayDeque<Integer> pending,Set<Integer> queued)throws IOException{
        if(calls>=MAX_CALLS||objects>=MAX_OBJECTS||System.nanoTime()>=deadline){bounded=true;return;}reader.check();calls++;
        int[] handles=reader.handles(storage,format,parent);log.append(String.format(Locale.ROOT,"\nGetHandles fmt=%04x parent=%08x: ",format,parent));
        if(handles==null){log.append("FAILED (not an empty result)");return;}log.append(handles.length).append(" handles");
        int seen=0;for(int h:handles){if(++seen>MAX_OBJECTS||objects>=MAX_OBJECTS||System.nanoTime()>=deadline){bounded=true;break;}if(h==0||h==-1||!visited.add(h))continue;
            reader.check();objects++;Item o=reader.info(h);if(o==null){log.append(String.format(Locale.ROOT,"\nGetObjectInfo %08x failed",h));continue;}
            if(o.jpeg())photos.put(h,o);else if(o.format==FOLDER&&queued.add(h)){if(queued.size()<=MAX_FOLDERS)pending.add(h);else bounded=true;}
        }
    }
}
