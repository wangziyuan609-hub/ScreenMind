#include <jni.h>
#include <sys/ioctl.h>
#include <errno.h>

/*
 * EVIOCGRAB needs its third argument to be non-zero. Android's public
 * android.system.Os.ioctlInt(FileDescriptor,int) calls ioctl(fd, cmd, 0),
 * which means "release", not "grab". This tiny JNI shim passes the argument
 * through so the volume-key devices can actually be taken away from the
 * system input reader.
 */
JNIEXPORT jint JNICALL Java_com_screenmind_app_KeyDaemon_nativeGrab(
        JNIEnv *env, jclass clazz, jobject fdObj, jint cmd, jint arg) {
    (void)clazz;
    jclass fdClass = (*env)->GetObjectClass(env, fdObj);
    if (fdClass == NULL) {
        return -100;
    }
    jfieldID field = (*env)->GetFieldID(env, fdClass, "descriptor", "I");
    if (field == NULL) {
        (*env)->ExceptionClear(env);
        return -101;
    }
    jint fd = (*env)->GetIntField(env, fdObj, field);
    if (fd < 0) {
        return -102;
    }
    errno = 0;
    int rc = ioctl(fd, (int)cmd, (int)arg);
    if (rc < 0) {
        return -errno;
    }
    return 0;
}
