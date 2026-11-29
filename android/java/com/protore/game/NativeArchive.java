package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Small read-only JNI API; libarchive never creates destination files. */
final class NativeArchive implements MultiArchive.Reader {
    static {System.loadLibrary("protoarchive");}
    private long handle;
    NativeArchive(File file)throws IOException{handle=open(file.getAbsolutePath());}
    public MultiArchive.Entry next()throws IOException{
        if(!next(handle))return null;
        byte[] raw=name(handle);long[] info=metadata(handle);
        String path=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
        boolean directory=info[1]==0040000;
        if(info[1]!=0100000&&!directory)throw new IOException("压缩包包含不支持的特殊文件");
        return new MultiArchive.Entry(path,info[0],directory,info[2]!=0,info[3]!=0);
    }
    public int read(byte[] buffer)throws IOException{return read(handle,buffer);}
    public void close(){long current=handle;handle=0;close(current);}
    private static native long open(String path)throws IOException;
    private static native boolean next(long handle)throws IOException;
    private static native byte[] name(long handle)throws IOException;
    private static native long[] metadata(long handle)throws IOException;
    private static native int read(long handle,byte[] buffer)throws IOException;
    private static native void close(long handle);
    static native String version();
}
