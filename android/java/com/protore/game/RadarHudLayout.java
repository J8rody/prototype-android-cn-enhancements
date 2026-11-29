package com.protore.game;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;

/** Generated AVM1 prefixes match the previously tested layouts; no game textures are embedded. */
final class RadarHudLayout {
    private static final String ORIGINAL="58cc3c9429c3cf0738ed0d01aafaca23699ab732d33b6d90acf7b2bed7b31f65";
    private static final String[] KNOWN={"0093daea300f4773c4d239a7e90db1e62e64f079a746e10714b9460c5b95a136","1a55c598bca28edf1c63113dd5649e70628e47a47ffa46504b001c5cb044fcf0","1b03636d93a3329ed641d3f76e44123d079c1369fc36ec0788294852bb574e2b","20a503f8830027ac69b8290b065e582cecef364bf52aba03f777a6bf3d3c8e6c","57e06afd678df87dcd958c054c8f55244492c648ecbb5a355b34dd486b544a2c","58cc3c9429c3cf0738ed0d01aafaca23699ab732d33b6d90acf7b2bed7b31f65","63d6074b2dc9dcc6532f0ef770df559d13d53835ff7c8f54a01c951886fd883f","fff229a58a1796f8d4e65803a2791aa8727a2c739a32e01e56c4195990d8ae87"};
    private static final byte[] LEFT=Base64.getDecoder().decode("lgQABAMITk6WAgAIKhxJEp0CAHMAlgYABAMIQQhFHE+WBgAEAwhDCEUcT5YRAAQDCFYGZi5lQGZmZmYEAQhRTpYCAAhSTpYEAAQBCFFOlgIACFNODAtPlhEABAMIXgYAAG5AAAAAAAQBCFFOlgIACF1OlgQABAEIUU6WAgAIU04MC0+ZAgAQAZYEAAQDCE5OlgIACDUcSRKdAgBzAJYGAAQDCEEIRRxPlgYABAMIQwhFHE+WEQAEAwhWBpmhcECamZmZBAEIUU6WAgAIUk6WBAAEAQhRTpYCAAhTTgwLT5YRAAQDCF4GzKRmQMzMzMwEAQhRTpYCAAhdTpYEAAQBCFFOlgIACFNODAtPmQIAiACWBAAEAwhOTpYCAAggHEkSnQIAcwCWBgAEAwhBCEUcT5YGAAQDCEMIRRxPlhEABAMIVgYzc1lAMzMzMwQBCFFOlgIACFJOlgQABAEIUU6WAgAIU04MC0+WEQAEAwheBgDQW0AAAAAABAEIUU6WAgAIXU6WBAAEAQhRTpYCAAhTTgwLT5kCAAAA");
    private static final byte[] RIGHT=Base64.getDecoder().decode("lgQABAMITk6WAgAIKhxJEp0CAIkAlgYABAMIQQhGHE+WBgAEAwhDCEUcT5YEAAQBCFFOlgIACFJOTJYEAAQBCFFOlgIACFNODAuHAQAKF5YLAAYAZ5FAzczMjAQKC4cBAAoXlgYABAMIVgQKT5YRAAQDCF4GAKBiQAAAAAAEAQhRTpYCAAhdTpYEAAQBCFFOlgIACFNODAtPmQIAPAGWBAAEAwhOTpYCAAg1HEkSnQIAiQCWBgAEAwhBCEYcT5YGAAQDCEMIRRxPlgQABAEIUU6WAgAIUk5MlgQABAEIUU6WAgAIU04MC4cBAAoXlgsABprpkkBmZmYmBAoLhwEACheWBgAEAwhWBApPlhEABAMIXgaZiVZAmJmZmQQBCFFOlgIACF1OlgQABAEIUU6WAgAIU04MC0+ZAgCeAJYEAAQDCE5OlgIACCAcSRKdAgCJAJYGAAQDCEEIRhxPlgYABAMIQwhFHE+WBAAEAQhRTpYCAAhSTkyWBAAEAQhRTpYCAAhTTgwLhwEACheWCwAGZliQQDMzM/MECguHAQAKF5YGAAQDCFYECk+WEQAEAwheBgBANEAAAAAABAEIUU6WAgAIXU6WBAAEAQhRTpYCAAhTTgwLT5kCAAAA");
    private RadarHudLayout(){}
    static String hash(byte[] data){
        try {byte[] digest=MessageDigest.getInstance("SHA-256").digest(data);StringBuilder out=new StringBuilder();
            for(byte b:digest)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static long u32(byte[] data,int at){return (data[at]&255L)|((data[at+1]&255L)<<8)|((data[at+2]&255L)<<16)|((data[at+3]&255L)<<24);}
    static void put(byte[] data,int at,long value,int bytes){for(int i=0;i<bytes;i++)data[at+i]=(byte)(value>>>(8*i));}
    static byte[] original(byte[] data)throws IOException{
        String hash=hash(data);boolean known=false;for(String accepted:KNOWN)known|=accepted.equals(hash);
        if(!known)throw new IOException("当前 protohud.gfx 不属于已验证的 HUD 版本，未修改 art.rcf");
        int growth=data.length-142192;if(growth<0||growth>1024||data[0]!='G'||data[1]!='F'||data[2]!='X'||u32(data,4)!=data.length)
            throw new IOException("HUD 布局结构不正确");
        byte[] result=new byte[142192];System.arraycopy(data,0,result,0,6092);
        System.arraycopy(data,6092+growth,result,6092,result.length-6092);
        put(result,6090,851,2);put(result,434,u32(data,434)-growth,4);put(result,4,result.length,4);
        if(!ORIGINAL.equals(hash(result)))throw new IOException("HUD 原始脚本校验失败");
        return result;
    }
    static byte[] build(byte[] current,int mode)throws IOException{
        byte[] source=original(current);if(mode!=1&&mode!=2)throw new IOException("无效的雷达位置");
        byte[] prefix=mode==1?LEFT:RIGHT;byte[] out=new byte[source.length+prefix.length];
        System.arraycopy(source,0,out,0,6092);System.arraycopy(prefix,0,out,6092,prefix.length);
        System.arraycopy(source,6092,out,6092+prefix.length,source.length-6092);
        put(out,6090,851+prefix.length,2);put(out,434,u32(source,434)+prefix.length,4);put(out,4,out.length,4);
        return out;
    }
    static boolean isManaged(byte[] data){
        String hash=hash(data);
        return hash.equals("57e06afd678df87dcd958c054c8f55244492c648ecbb5a355b34dd486b544a2c")||
               hash.equals("fff229a58a1796f8d4e65803a2791aa8727a2c739a32e01e56c4195990d8ae87");
    }
}
