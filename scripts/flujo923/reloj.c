#include <jni.h>
#include <stdint.h>
#include <string.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>
#define DEF(fn) Java_com_hfrc_ottnavigator_lab_DisplayStamps_##fn
#define D ((EGLDisplay)(uintptr_t)d)
#define S ((EGLSurface)(uintptr_t)s)
static _Thread_local PFNEGLGETNEXTFRAMEIDANDROIDPROC nextId;
static _Thread_local PFNEGLGETFRAMETIMESTAMPSANDROIDPROC timestamps;
JNIEXPORT jint JNICALL DEF(enable)(JNIEnv *env, jclass cls, jlong d, jlong s) {
    const char *ext=eglQueryString(D,EGL_EXTENSIONS);
    if(!ext || !strstr(ext,"EGL_ANDROID_get_frame_timestamps"))return -1;
    nextId=(PFNEGLGETNEXTFRAMEIDANDROIDPROC)eglGetProcAddress("eglGetNextFrameIdANDROID");
    timestamps=(PFNEGLGETFRAMETIMESTAMPSANDROIDPROC)eglGetProcAddress("eglGetFrameTimestampsANDROID");
    PFNEGLGETFRAMETIMESTAMPSUPPORTEDANDROIDPROC supports=
       (PFNEGLGETFRAMETIMESTAMPSUPPORTEDANDROIDPROC)eglGetProcAddress("eglGetFrameTimestampSupportedANDROID");
    if(!nextId || !timestamps || !supports)return -2;
    if(!eglSurfaceAttrib(D,S,EGL_TIMESTAMPS_ANDROID,EGL_TRUE)){eglGetError();return -3;}
    if(supports(D,S,EGL_DISPLAY_PRESENT_TIME_ANDROID))return 2;
    if(supports(D,S,EGL_COMPOSITION_LATCH_TIME_ANDROID))return 3;
    return -4;
}
JNIEXPORT jlong JNICALL DEF(next)(JNIEnv *env,jclass cls,jlong d,jlong s) {
    EGLuint64KHR id=0;
    if(nextId && nextId(D,S,&id))return (jlong)id;
    eglGetError();return -1;
}
JNIEXPORT jlong JNICALL DEF(stamp)(JNIEnv *env,jclass cls,jlong d,jlong s,jlong frame,jint kind){
    EGLint name=kind==2 ? EGL_DISPLAY_PRESENT_TIME_ANDROID : EGL_COMPOSITION_LATCH_TIME_ANDROID;
    EGLnsecsANDROID time=EGL_TIMESTAMP_INVALID_ANDROID;
    if(timestamps && timestamps(D,S,(EGLuint64KHR)frame,1,&name,&time))return (jlong)time;
    eglGetError();return -1;
}
