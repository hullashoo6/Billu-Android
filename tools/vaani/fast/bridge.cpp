#include <jni.h>
#include "whisper.h"
#include <vector>
#include <string>
#include <mutex>
static std::mutex gate;
static whisper_context *ctx=nullptr;
static void quiet(enum ggml_log_level,const char*,void*){}
extern "C" JNIEXPORT jbyteArray JNICALL Java_app_sahayak_ui_VaaniFast_decode(JNIEnv* e,jobject,jstring path,jbyteArray data,jint len) {
 std::lock_guard<std::mutex> lock(gate);
 if(len<6400 || len>480000 || len>e->GetArrayLength(data))return nullptr;
 if(!ctx){
  whisper_log_set(quiet,nullptr);
  auto cp=whisper_context_default_params();cp.use_gpu=false;cp.flash_attn=false;
  const char *p=e->GetStringUTFChars(path,nullptr);
  if(!p)return nullptr;
  ctx=whisper_init_from_file_with_params(p,cp);
  e->ReleaseStringUTFChars(path,p);
  if(!ctx)return nullptr;
 }
 std::vector<float> audio(len/2);
 auto b=e->GetByteArrayElements(data,nullptr);
 if(!b)return nullptr;
 for(int i=0;i<len/2;i++)audio[i]=((b[i*2]&255)+256*int(b[i*2+1]))/32768.f;
 e->ReleaseByteArrayElements(data,b,JNI_ABORT);
 auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
 p.n_threads=4;p.language="hi";p.translate=false;p.no_context=true;p.single_segment=true;
 p.print_progress=false;p.print_realtime=false;p.print_timestamps=false;p.no_timestamps=true;
 p.suppress_blank=true;p.temperature_inc=0;p.greedy.best_of=1;p.max_tokens=64;
 p.audio_ctx=std::min(1500, ((int(audio.size())/320+64+31)/32)*32);
 int rc=whisper_full(ctx,p,audio.data(),audio.size());
 std::fill(audio.begin(),audio.end(),0.f);
 if(rc)return nullptr;
 std::string s;
 for(int i=0;i<whisper_full_n_segments(ctx);++i)s+=whisper_full_get_segment_text(ctx,i);
 auto out=e->NewByteArray(s.size());
 if(out)e->SetByteArrayRegion(out,0,s.size(),reinterpret_cast<const jbyte*>(s.data()));
 return out;
}
