from backup import *
import tempfile
java=P(os.environ['ProgramFiles'])/'Android/Android Studio/jbr/bin/java.exe'
src=(a/'app/src/main/java/app/sahayak/ui/VaaniTransfer.java').read_text()
source=src.rstrip()[:-1]+r'''
 public static void main(String[] args)throws Exception{
  File dir=new File(args[0]),part=new File(dir,NAME+".part");
  if(args.length==2){
    try(InputStream in=new FileInputStream(args[1]);FileOutputStream out=new FileOutputStream(part)){
     byte[] b=new byte[65536];
     for(int i=0;i<3000;i++){if(in.readNBytes(b,0,b.length)!=b.length)throw new EOFException();out.write(b);}
    }
    long offset=part.length();
    try{stage(dir,()->part.length()>=offset+131072);throw new AssertionError();}
    catch(InterruptedIOException ok){if(part.length()<=offset||part.length()>=SIZE)throw new AssertionError();}
    System.out.println("stopped after "+part.length()+" bytes");
  }else{
    System.out.println("new process sees "+part.length());
    if(!"verified".equals(stage(dir,()->false)))throw new AssertionError();
    System.out.println("final "+hash(new File(dir,NAME+".bin"),()->false));
  }
 }
}
'''
with tempfile.TemporaryDirectory() as t:
 f=P(t)/'VaaniTransfer.java';f.write_text(source)
 sp.run([java,f,t,n/'Workspace/CP04v3/vaani.bin'],check=True)
 sp.run([java,f,t],check=True)
