package dev.apksim;

import android.graphics.Bitmap;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/**
 * An app's own calls that see an ARGB_8888 bitmap's pixels as memory: {@code Bitmap.copyPixelsFromBuffer} and
 * {@code copyPixelsToBuffer}. Android documents that memory as R, G, B, A; Skia on macOS keeps B, G, R, A
 * ({@link NativeBitmaps#bgra}). MethodTranslator sends the app's calls here. apksim and Robolectric call the platform's
 * methods, in the Mac's order. The planes of an app's ImageReader are R, G, B, A of themselves (GraphicFrame.rgba).
 */
public final class BitmapPixels {
  private static final int CHUNK = 4096;

  private BitmapPixels() {}

  public static void copyPixelsFromBuffer(Bitmap bitmap, Buffer src) {
    int bytes = swapped(bitmap, src);
    if (bytes == 0) {
      bitmap.copyPixelsFromBuffer(src);
      return;
    }
    // The caller's buffer is not to change, and may be read-only.
    ByteBuffer own = ByteBuffer.allocate(bytes);
    int at = src.position(), elements = bytes >> shift(src);
    switch (src) {
      case ByteBuffer b -> own.put(0, b, at, elements);
      case ShortBuffer s -> own.order(s.order()).asShortBuffer().put(0, s, at, elements);
      case IntBuffer i -> own.order(i.order()).asIntBuffer().put(0, i, at, elements);
      default -> throw new AssertionError(src);
    }
    swap(own, 0, bytes);
    bitmap.copyPixelsFromBuffer(own);
    src.position(at + elements);
  }

  public static void copyPixelsToBuffer(Bitmap bitmap, Buffer dst) {
    int bytes = swapped(bitmap, dst);
    if (bytes == 0 || dst.isReadOnly()) {
      bitmap.copyPixelsToBuffer(dst);
      return;
    }
    int at = dst.position(), elements = bytes >> shift(dst);
    if (dst instanceof ByteBuffer b) {
      bitmap.copyPixelsToBuffer(b);
      swap(b, at, bytes);
      return;
    }
    ByteBuffer own = ByteBuffer.allocate(bytes);
    bitmap.copyPixelsToBuffer(own);
    swap(own, 0, bytes);
    if (dst instanceof ShortBuffer s) s.put(at, own.order(s.order()).rewind().asShortBuffer(), 0, elements);
    else if (dst instanceof IntBuffer i) i.put(at, own.order(i.order()).rewind().asIntBuffer(), 0, elements);
    dst.position(at + elements);
  }

  /** The bytes a call moves when red and blue must change places; 0 for the platform's own call, with its errors. */
  private static int swapped(Bitmap bitmap, Buffer buffer) {
    int shift = shift(buffer);
    if (shift < 0 || bitmap.isRecycled() || bitmap.getConfig() != Bitmap.Config.ARGB_8888 || !NativeBitmaps.bgra()) {
      return 0;
    }
    int bytes = bitmap.getByteCount();
    return (long) buffer.remaining() << shift < bytes ? 0 : bytes;
  }

  private static int shift(Buffer b) {
    return b instanceof ByteBuffer ? 0 : b instanceof ShortBuffer ? 1 : b instanceof IntBuffer ? 2 : -1;
  }

  /** Swaps the first and third byte of each pixel, whatever the buffer's order; its position and limit stay. */
  static void swap(ByteBuffer pixels, int at, int bytes) {
    IntBuffer words = pixels.duplicate().order(ByteOrder.LITTLE_ENDIAN).limit(at + bytes).position(at).asIntBuffer();
    int[] chunk = new int[Math.min(CHUNK, words.capacity())];
    for (int from = 0; from < words.capacity(); from += chunk.length) {
      int n = Math.min(chunk.length, words.capacity() - from);
      words.get(from, chunk, 0, n);
      for (int i = 0; i < n; i++) {
        int v = chunk[i];
        chunk[i] = v & 0xff00ff00 | (v & 0xff) << 16 | v >>> 16 & 0xff;
      }
      words.put(from, chunk, 0, n);
    }
  }
}
