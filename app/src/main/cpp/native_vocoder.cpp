// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <mutex>
#include <memory>
#include "mbevocoder.h"
// The fixed-point implementation has shared globals. Serialize all codec calls.
static std::mutex gate;
extern "C" JNIEXPORT jlong JNICALL Java_br_com_yuriphb_dmr_NativeVocoder_create(JNIEnv*,jclass) {
    std::lock_guard<std::mutex> lock(gate);
    try {return reinterpret_cast<jlong>(new MBEVocoder());} catch (...) {return 0;}
}
extern "C" JNIEXPORT void JNICALL Java_br_com_yuriphb_dmr_NativeVocoder_destroy(JNIEnv*,jclass,jlong h) {
    std::lock_guard<std::mutex> lock(gate);
    delete reinterpret_cast<MBEVocoder*>(h);
}
extern "C" JNIEXPORT void JNICALL Java_br_com_yuriphb_dmr_NativeVocoder_encodeFrame(JNIEnv* env,jclass,jlong h,jshortArray samples,jbyteArray bits) {
    if(!h || env->GetArrayLength(samples)!=160 || env->GetArrayLength(bits)!=9) return;
    int16_t pcm[160]; uint8_t ambe[9]={};
    env->GetShortArrayRegion(samples,0,160,pcm);
    std::lock_guard<std::mutex> lock(gate);
    reinterpret_cast<MBEVocoder*>(h)->encode_2450x1150(pcm,ambe);
    env->SetByteArrayRegion(bits,0,9,reinterpret_cast<jbyte*>(ambe));
}
extern "C" JNIEXPORT void JNICALL Java_br_com_yuriphb_dmr_NativeVocoder_decodeFrame(JNIEnv* env,jclass,jlong h,jbyteArray bits,jshortArray samples) {
    if(!h || env->GetArrayLength(samples)!=160 || env->GetArrayLength(bits)!=9) return;
    int16_t pcm[160]={}; uint8_t ambe[9];
    env->GetByteArrayRegion(bits,0,9,reinterpret_cast<jbyte*>(ambe));
    std::lock_guard<std::mutex> lock(gate);
    reinterpret_cast<MBEVocoder*>(h)->decode_2450x1150(pcm,ambe);
    env->SetShortArrayRegion(samples,0,160,pcm);
}
