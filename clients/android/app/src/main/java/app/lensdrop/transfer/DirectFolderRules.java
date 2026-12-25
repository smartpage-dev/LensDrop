package app.lensdrop.transfer;

/** Exact primary shared-storage directory only; never aliases another folder or event. */
final class DirectFolderRules {
    static String relative(String id){
        if(id==null||!id.startsWith("primary:"))throw new IllegalArgumentException("Choose a folder in internal shared storage.");
        String path=id.substring(8);
        if(path.isEmpty()||path.startsWith("/")||path.endsWith("/")||path.contains("\\"))throw new IllegalArgumentException("Choose a specific shared folder, not the storage root.");
        for(String part:path.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))throw new IllegalArgumentException("Invalid shared folder path.");
        return path+"/";
    }
    static boolean child(String treeId,String childId){
        if(treeId==null||childId==null||!childId.startsWith(treeId+"/"))return false;
        String name=childId.substring(treeId.length()+1);return !name.isEmpty()&&!name.contains("/")&&!name.contains("\\")&&!name.equals(".")&&!name.equals("..");
    }
    static boolean jpeg(String name){return name!=null&&!name.contains("/")&&!name.contains("\\")&&name.toLowerCase(java.util.Locale.ROOT).matches(".+\\.jpe?g$");}
    static boolean stableMetadata(long bytes,long modified){return bytes>0&&modified>0;}
}
