package app.sahayak.ui;
import java.io.*;
import java.net.*;
import java.security.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.function.BooleanSupplier;

public final class VaaniTransfer {
 static final String SOURCE="https://huggingface.co/skaturanus/whisper-vaani-hindi-ggml/resolve/a5dadfba594c5c5f16e151d8917574793342d7fc/whisper-small-vaani-ggml-q6.bin?download=true";
 static final String SHA="0c177e83f5924fcf9e94e729038314e1ba80e3e750ada5d379e977d79cd1ba74";
 static final long SIZE=206820806L;
 static final String NAME="vaani-q6-"+SHA.substring(0,12);
 static void check(BooleanSupplier stop) throws IOException {
    if(stop.getAsBoolean()) throw new InterruptedIOException();
 }
 static String hash(File f,BooleanSupplier stop) throws IOException {
    MessageDigest md;
    try {md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    try(InputStream in=new FileInputStream(f)){
       byte[] b=new byte[131072];
       for(int n;(n=in.read(b))!=-1;){check(stop);md.update(b,0,n);}
    }
    StringBuilder result=new StringBuilder();
    for(byte x:md.digest())result.append(String.format(Locale.ROOT,"%02x",x&255));
    return result.toString();
 }
 static void receive(File part,long size,int status,String range,InputStream in,BooleanSupplier stop)throws IOException {
    long pos=part.length();
    if(status==206){
       if(!("bytes "+pos+"-"+(size-1)+"/"+size).equals(range))throw new IOException("range");
    }else if(status==200){pos=0;}else throw new IOException("status");
    try(FileOutputStream out=new FileOutputStream(part,pos>0)){
       byte[] b=new byte[65536];
       for(int n;(n=in.read(b))!=-1;){
          check(stop);
          if(n>size-pos)throw new IOException("oversize");
          out.write(b,0,n);pos+=n;
       }
       out.getFD().sync();
    }
    if(pos!=size)throw new EOFException();
 }
 static synchronized String stage(File dir,BooleanSupplier stop)throws IOException{
    File part=new File(dir,NAME+".part"), ready=new File(dir,NAME+".bin"),bad=new File(dir,NAME+".bad");
    if(bad.exists())return "blocked";
    if(ready.length()==SIZE && SHA.equals(hash(ready,stop)))return "verified";
    if(ready.exists())Files.delete(ready.toPath());
    if(part.length()>SIZE)Files.delete(part.toPath());
    check(stop);
    if(dir.getUsableSpace()<SIZE-part.length()+67108864L)return "space";
    if(part.length()<SIZE){
       HttpURLConnection c=(HttpURLConnection)new URL(SOURCE).openConnection();
       try{
          c.setConnectTimeout(20000);c.setReadTimeout(30000);
          c.setRequestProperty("Accept-Encoding","identity");
          if(part.length()>0)c.setRequestProperty("Range","bytes="+part.length()+"-");
          int code=c.getResponseCode();
          if(!"https".equals(c.getURL().getProtocol()))throw new IOException("transport");
          if(code==416){Files.deleteIfExists(part.toPath());throw new IOException("range");}
          try(InputStream in=c.getInputStream()){receive(part,SIZE,code,c.getHeaderField("Content-Range"),in,stop);}
       }finally{c.disconnect();}
    }
    if(!SHA.equals(hash(part,stop))){
       Files.delete(part.toPath());
       if(!new File(dir,NAME+".retry").createNewFile()){bad.createNewFile();return "blocked";}
       throw new IOException("integrity");
    }
    check(stop);
    Files.move(part.toPath(),ready.toPath(),StandardCopyOption.ATOMIC_MOVE);
    Files.deleteIfExists(new File(dir,NAME+".retry").toPath());
    return "verified";
 }
}
