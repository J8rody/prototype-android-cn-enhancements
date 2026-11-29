// Read-only libarchive bridge. All destination paths, quotas and writes are controlled by Java.
#include <jni.h>
#include <archive.h>
#include <archive_entry.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

typedef struct {struct archive* reader;struct archive_entry* entry;} State;
static void fail(JNIEnv* env,const char* message){
    jclass type=(*env)->FindClass(env,"java/io/IOException");
    if(type)(*env)->ThrowNew(env,type,message?message:"Archive read failed");
}
static State* state(JNIEnv* env,jlong handle){
    if(!handle){fail(env,"Archive is closed");return NULL;}
    return (State*)(uintptr_t)handle;
}
JNIEXPORT jlong JNICALL Java_com_protore_game_NativeArchive_open(JNIEnv* env,jclass type,jstring path){
    (void)type;State* s=(State*)calloc(1,sizeof(State));
    if(!s){fail(env,"Cannot allocate archive reader");return 0;}
    s->reader=archive_read_new();
    if(!s->reader){free(s);fail(env,"Cannot allocate archive reader");return 0;}
    archive_read_support_filter_none(s->reader);
    archive_read_support_format_zip(s->reader);archive_read_support_format_7zip(s->reader);
    archive_read_support_format_rar(s->reader);archive_read_support_format_rar5(s->reader);
    int result;
#ifdef _WIN32
    const jchar* name=(*env)->GetStringChars(env,path,NULL);
    if(!name){archive_read_free(s->reader);free(s);return 0;}
    jsize size=(*env)->GetStringLength(env,path);
    wchar_t* copy=(wchar_t*)calloc((size_t)size+1,sizeof(wchar_t));
    if(!copy){(*env)->ReleaseStringChars(env,path,name);archive_read_free(s->reader);free(s);fail(env,"Out of memory");return 0;}
    memcpy(copy,name,(size_t)size*sizeof(jchar));(*env)->ReleaseStringChars(env,path,name);
    result=archive_read_open_filename_w(s->reader,copy,65536);free(copy);
#else
    const char* name=(*env)->GetStringUTFChars(env,path,NULL);
    if(!name){archive_read_free(s->reader);free(s);return 0;}
    result=archive_read_open_filename(s->reader,name,65536);(*env)->ReleaseStringUTFChars(env,path,name);
#endif
    if(result!=ARCHIVE_OK){fail(env,archive_error_string(s->reader));archive_read_free(s->reader);free(s);return 0;}
    return (jlong)(uintptr_t)s;
}
JNIEXPORT jboolean JNICALL Java_com_protore_game_NativeArchive_next(JNIEnv* env,jclass type,jlong handle){
    (void)type;State* s=state(env,handle);if(!s)return JNI_FALSE;
    int result=archive_read_next_header(s->reader,&s->entry);
    if(result==ARCHIVE_EOF)return JNI_FALSE;
    if(result!=ARCHIVE_OK){fail(env,archive_error_string(s->reader));return JNI_FALSE;}
    return JNI_TRUE;
}
JNIEXPORT jbyteArray JNICALL Java_com_protore_game_NativeArchive_name(JNIEnv* env,jclass type,jlong handle){
    (void)type;State* s=state(env,handle);if(!s)return NULL;
    const char* name=archive_entry_pathname_utf8(s->entry);
    if(!name){fail(env,"Archive filename cannot be converted to UTF-8");return NULL;}
    size_t size=strlen(name);if(size>8192){fail(env,"Archive path is too long");return NULL;}
    jbyteArray bytes=(*env)->NewByteArray(env,(jsize)size);
    if(bytes)(*env)->SetByteArrayRegion(env,bytes,0,(jsize)size,(const jbyte*)name);return bytes;
}
JNIEXPORT jlongArray JNICALL Java_com_protore_game_NativeArchive_metadata(JNIEnv* env,jclass type,jlong handle){
    (void)type;State* s=state(env,handle);if(!s)return NULL;
    jlong values[]={archive_entry_size_is_set(s->entry)?archive_entry_size(s->entry):-1,
        archive_entry_filetype(s->entry),archive_entry_symlink(s->entry)!=NULL||archive_entry_hardlink(s->entry)!=NULL,
        archive_entry_is_encrypted(s->entry)};
    jlongArray result=(*env)->NewLongArray(env,4);if(result)(*env)->SetLongArrayRegion(env,result,0,4,values);return result;
}
JNIEXPORT jint JNICALL Java_com_protore_game_NativeArchive_read(JNIEnv* env,jclass type,jlong handle,jbyteArray buffer){
    (void)type;State* s=state(env,handle);if(!s)return -1;
    jsize size=(*env)->GetArrayLength(env,buffer);jbyte* bytes=(*env)->GetByteArrayElements(env,buffer,NULL);if(!bytes)return -1;
    la_ssize_t count=archive_read_data(s->reader,bytes,(size_t)size);(*env)->ReleaseByteArrayElements(env,buffer,bytes,0);
    if(count<0){fail(env,archive_error_string(s->reader));return -1;}return count==0?-1:(jint)count;
}
JNIEXPORT void JNICALL Java_com_protore_game_NativeArchive_close(JNIEnv* env,jclass type,jlong handle){
    (void)env;(void)type;if(!handle)return;State* s=(State*)(uintptr_t)handle;archive_read_free(s->reader);free(s);
}
JNIEXPORT jstring JNICALL Java_com_protore_game_NativeArchive_version(JNIEnv* env,jclass type){
    (void)type;return (*env)->NewStringUTF(env,archive_version_details());
}
