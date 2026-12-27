package com.example.utils;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

/** Validate image headers and bound the decoded raster size on small servers. */
public final class ImageContentValidator {
    private ImageContentValidator() {}

    private static void dimensions(long width, long height) throws IOException {
        if (width < 1 || height < 1 || width > 6000 || height > 6000 || width * height > 25_000_000L) {
            throw new IOException("Image dimensions");
        }
    }

    public static void validateRaster(byte[] data) throws IOException {
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Image reader");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                dimensions(width, height);
                // Decode a bounded raster; store the original bytes without reducing image quality.
                int step = Math.max(1, (Math.max(width, height) + 1599) / 1600);
                var param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                var decoded = reader.read(0, param);
                if (decoded == null) throw new IOException("Image content");
                decoded.flush();
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean tag(byte[] d, int i, String name) {
        if (i < 0 || i > d.length - 4) return false;
        for (int j = 0; j < 4; j++) if (d[i+j] != name.charAt(j)) return false;
        return true;
    }

    private static int u8(byte[] d, int i) { return d[i] & 255; }
    private static int u16(byte[] d, int i) { return u8(d,i) | u8(d,i+1) << 8; }
    private static int u24(byte[] d, int i) { return u16(d,i) | u8(d,i+2) << 16; }
    private static long u32(byte[] d, int i) { return u24(d,i) | ((long) u8(d,i+3) << 24); }

    private static void bitstreamDimensions(byte[] d, int chunk, int offset, int size, int maxWidth, int maxHeight) throws IOException {
        int width, height;
        if (tag(d, chunk, "VP8 ")) {
            if (size < 11 || (u8(d,offset) & 1) != 0 || u8(d,offset+3) != 0x9d ||
                    u8(d,offset+4) != 1 || u8(d,offset+5) != 0x2a) throw new IOException("VP8 header");
            width = u16(d,offset+6) & 0x3fff;
            height = u16(d,offset+8) & 0x3fff;
        } else {
            if (size < 6 || u8(d,offset) != 0x2f || (u8(d,offset+4) & 0xe0) != 0) throw new IOException("VP8L header");
            long bits = u32(d,offset+1);
            width = (int)(bits & 0x3fff) + 1;
            height = (int)((bits >> 14) & 0x3fff) + 1;
        }
        dimensions(width, height);
        if (maxWidth > 0 && (width != maxWidth || height != maxHeight)) throw new IOException("WebP frame dimensions");
    }

    private static int chunkEnd(byte[] d, int pos, int limit) throws IOException {
        if (pos > limit - 8) throw new IOException("Truncated WebP chunk");
        long size = u32(d,pos+4);
        long end = (long)pos + 8 + size + (size & 1);
        if (end > limit) throw new IOException("Truncated WebP chunk");
        return (int)end;
    }

    /** JDK has no built-in WebP decoder; validate RIFF length, frame headers and dimensions. */
    public static void validateWebP(byte[] data) throws IOException {
        if (data.length < 20 || !tag(data,0,"RIFF") || !tag(data,8,"WEBP") ||
                u32(data,4) != data.length - 8L) throw new IOException("WebP container");
        int width = 0, height = 0, frames = 0, still = 0;
        boolean animated = false;
        for (int pos = 12; pos < data.length;) {
            int end = chunkEnd(data,pos,data.length), start = pos+8, size = (int)u32(data,pos+4);
            if (tag(data,pos,"VP8X")) {
                if (pos != 12 || size != 10) throw new IOException("WebP extended header");
                width = u24(data,start+4)+1;
                height = u24(data,start+7)+1;
                dimensions(width,height);
                animated = (u8(data,start) & 2) != 0;
            } else if (tag(data,pos,"VP8 ") || tag(data,pos,"VP8L")) {
                bitstreamDimensions(data,pos,start,size,width,height);
                still++;
            } else if (tag(data,pos,"ANMF")) {
                if (!animated || size < 24) throw new IOException("WebP animation frame");
                int w = u24(data,start+6)+1, h = u24(data,start+9)+1;
                dimensions(w,h);
                if (2L*u24(data,start)+w > width || 2L*u24(data,start+3)+h > height)
                    throw new IOException("WebP animation canvas");
                int frameEnd = start+size, chunks = 0;
                for (int sub = start+16; sub < frameEnd;) {
                    int next = chunkEnd(data,sub,frameEnd);
                    if (tag(data,sub,"VP8 ") || tag(data,sub,"VP8L")) {
                        bitstreamDimensions(data,sub,sub+8,(int)u32(data,sub+4),w,h);
                        chunks++;
                    }
                    sub = next;
                }
                if (chunks != 1) throw new IOException("WebP animation image");
                frames++;
            }
            pos = end;
        }
        if (animated ? frames == 0 || still != 0 : still != 1 || frames != 0)
            throw new IOException("WebP image missing");
    }
}
