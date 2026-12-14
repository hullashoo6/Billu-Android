package app.sahayak.ui;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

public final class NanoV5 {
 static class Layer{
  int w,h;ByteBuffer map;int at;float[] scale,bias;
  Layer(ByteBuffer buf,int n,int m,boolean bi){
   w=m;h=n;map=buf;at=buf.position();buf.position(at+n*m);
   scale=new float[n];bias=new float[n];
   for(int i=0;i<n;i++)scale[i]=buf.getFloat();
   if(bi)for(int i=0;i<n;i++)bias[i]=buf.getFloat();
  }
  void add(float[] y,float[] x){
   for(int i=0;i<h;i++){float v=0;int p=at+i*w;for(int j=0;j<w;j++)v+=map.get(p+j)*x[j];y[i]+=bias[i]+v*scale[i];}
  }
 }
 static class Brain{
  int w,h;JSONObject vocab;JSONArray labels,modes;Layer E,A,R,O;
  Brain(android.content.Context context)throws Exception{
   try(android.content.res.AssetFileDescriptor asset=context.getAssets().openFd("billu_v5.bin");
       FileInputStream f=asset.createInputStream()){
    FileChannel ch=f.getChannel();ByteBuffer buf=ch.map(FileChannel.MapMode.READ_ONLY,asset.getStartOffset(),asset.getLength()).order(ByteOrder.LITTLE_ENDIAN);
    int n=0;while(buf.get(n)!=10)n++;byte[] header=new byte[n];buf.get(header);buf.get();
    JSONObject spec=new JSONObject(new String(header,"UTF-8"));w=spec.getInt("width");h=spec.getInt("hidden");vocab=spec.getJSONObject("vocab");
    if(spec.getInt("params")!=19670977 || spec.getInt("version")!=5)throw new IOException("Unexpected model");
    JSONArray cls=spec.getJSONArray("classes");labels=cls.getJSONArray(0);modes=cls.getJSONArray(1);
    E=new Layer(buf,vocab.length()+1,w,false);A=new Layer(buf,h,w,true);R=new Layer(buf,h,h,false);
    // Bias and scale arrays follow every output row, including auxiliary heads.
    int total=0;for(int i=0;i<cls.length();i++)total+=cls.getJSONArray(i).length();
    O=new Layer(buf,total,w+h,true);if(buf.hasRemaining())throw new IOException("size");
   }
  }
  int add(float[] x,String s){int id=vocab.optInt(s,0);if(id==0)return 0;float scale=E.scale[id];for(int j=0;j<w;j++)x[j]+=scale*E.map.get(E.at+id*w+j);return 1;}
  volatile float margin = Float.NaN;
  String score(String t,Map<String,String> ctx)throws Exception{
   String[] tokens=Normalizer.normalize(t.toLowerCase(Locale.ROOT),Normalizer.Form.NFKC).replace("़","").replaceAll("[।,?!]"," ").trim().split("\\s+");
   float[][] u=new float[4][w];int[] cnt=new int[4];
   for(String k:ctx.keySet())for(int i=0;i<3;i++)cnt[0]+=add(u[0],"@"+k+"="+ctx.get(k));
   for(int i=0;i<tokens.length;i++){
    int j=4*i/tokens.length;String s=tokens[i];float[] v=u[j];
    for(int r=0;r<2;r++)cnt[j]+=add(v,"#"+s);
    if(i>0)cnt[j]+=add(v,"~"+tokens[i-1]+" "+s);
    String y="^"+s+"$";
    for(int n=3;n<=4;n++)for(int p=0;p+n<=y.length();p++)cnt[j]+=add(v,y.substring(p,p+n));
   }
   if(cnt[0]+cnt[1]+cnt[2]+cnt[3]==0)return "UNKNOWN/withhold";
   float[] z=new float[w+h],prev=new float[h];
   for(int i=0;i<4;i++){
    float norm=(float)Math.sqrt(Math.max(1,cnt[i]));
    for(int j=0;j<w;j++){u[i][j]/=norm;z[j]+=.5f*u[i][j];}
    float[] next=new float[h];A.add(next,u[i]);R.add(next,prev);
    for(int j=0;j<h;j++)next[j]=(float)Math.tanh(next[j]);prev=next;
   }
   System.arraycopy(prev,0,z,w,h);float[] out=new float[O.h];O.add(out,z);
   int k=0,m=labels.length();for(int i=1;i<labels.length();i++)if(out[i]>out[k])k=i;
   for(int i=labels.length();i<labels.length()+modes.length();i++)if(out[i]>out[m])m=i;
   float second = -Float.MAX_VALUE;
   for(int i=0;i<labels.length();i++) if(i!=k) second=Math.max(second,out[i]);
   margin=out[k]-second;
   return labels.getString(k)+"/"+modes.getString(m-labels.length());
  }
 }

 private final Brain core;
 public NanoV5(android.content.Context app) throws Exception {
   core=new Brain(app);
   if(!predict("बत्ती जला दो").equals("FLASHLIGHT_ON/candidate") ||
      !predict("मत नाचो").equals("STOP_CANCEL/withhold") ||
      !predict("बेटे से बात करनी है").equals("CALL_CONTACT/resolve_contact"))
     throw new IOException("V5 self-test");
   android.util.Log.i("BilluNano","V5 20M ready; 3/3 self-tests passed");
 }
 public float intentMargin(){return core.margin;}
 public String predict(String t)throws Exception {
   core.margin=Float.NaN;
   if(t.isEmpty() || t.length()>160)return "UNKNOWN/withhold";
   return core.score(t,Collections.emptyMap());
 }
}