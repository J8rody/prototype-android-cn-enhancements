package android.graphics;
public class BitmapFactory {
    public static Bitmap decodeByteArray(byte[] data,int offset,int length) {
        try {
            java.awt.image.BufferedImage image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data,offset,length));
            return image==null?null:new Bitmap(image.getWidth(),image.getHeight());
        } catch(java.io.IOException exception) {return null;}
    }
}
