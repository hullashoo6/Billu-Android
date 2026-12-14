from backup import *
sdk=P(os.environ['LOCALAPPDATA'])/'Android/Sdk'
cm=sdk/'cmake/3.22.1/bin'
src=n/'Workspace/whisper-android'
assert git(src,'rev-parse','HEAD')=='4979e04f5dcaccb36057e059bbaed8a2f5288315'
P('CMakeLists.txt').write_text('''cmake_minimum_required(VERSION 3.22)
project(billu LANGUAGES C CXX)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_CXX_STANDARD 17)
add_subdirectory("../whisper-android" whisper)
add_library(billuvaanifast SHARED bridge.cpp)
target_link_libraries(billuvaanifast PRIVATE whisper android log)
target_link_options(billuvaanifast PRIVATE "-Wl,-z,max-page-size=16384")
''')
P('bridge.cpp').write_text(r'''#include <jni.h>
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
''')
import time
for i in range(240):
 if (sdk/'ndk/27.2.12479018/source.properties').exists() and (cm/'cmake.exe').exists():break
 time.sleep(4)
sp.run([cm/'cmake.exe','-S','.','-B','native','-G','Ninja','-DCMAKE_MAKE_PROGRAM='+str(cm/'ninja.exe'),'-DCMAKE_TOOLCHAIN_FILE='+str(sdk/'ndk/27.2.12479018/build/cmake/android.toolchain.cmake'),'-DANDROID_ABI=arm64-v8a','-DANDROID_PLATFORM=android-26','-DCMAKE_BUILD_TYPE=Release','-DANDROID_STL=c++_static','-DBUILD_SHARED_LIBS=OFF','-DGGML_OPENMP=OFF','-DGGML_NATIVE=OFF','-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16','-DWHISPER_BUILD_EXAMPLES=OFF','-DWHISPER_BUILD_TESTS=OFF','-DGGML_LLAMAFILE=OFF'],check=True)
sp.run([cm/'cmake.exe','--build','native','--target','billuvaanifast','-j','3'],check=True)
