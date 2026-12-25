package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.security.*;import java.util.*;
public class CopyVerifierTest {
 static void expect(boolean ok){if(!ok)throw new AssertionError();}
 static void fails(RunnableIO f)throws Exception{try{f.run();throw new AssertionError("expected failure");}catch(IOException expected){}}
 interface RunnableIO{void run()throws Exception;}
 public static void main(String[] args)throws Exception{File d=Files.createTempDirectory("probe-test").toFile();try{
 expect(CopyVerifier.jpegName("IMG_1.JPG"));expect(!CopyVerifier.jpegName("IMG.RW2"));fails(()->CopyVerifier.checkSize(CopyVerifier.LIMIT+1,Long.MAX_VALUE));fails(()->CopyVerifier.checkSize(10,20));
 ByteArrayOutputStream image=new ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(32,24,java.awt.image.BufferedImage.TYPE_INT_RGB),"jpeg",image);byte[] data=image.toByteArray();File part=new File(d,"one.part");Files.write(part.toPath(),data);fails(()->CopyVerifier.hash(part,10));File first=CopyVerifier.commit(part,d,data.length);expect(first.exists()&&!part.exists());expect(first.getName().equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))+".jpg"));Files.write(part.toPath(),data);expect(CopyVerifier.commit(part,d,data.length).equals(first)&&!part.exists());Files.write(part.toPath(),new byte[]{1,2,3,4});fails(()->CopyVerifier.commit(part,d,4));expect(first.exists());System.out.println("PASS: extension, size limit, reserve, exact length, JPEG structure, SHA-256 naming, duplicate reuse, corrupt rejection");
 }finally{for(File f:Objects.requireNonNull(d.listFiles()))f.delete();d.delete();}}
}
