package dev.archivo.plus;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

final class ArchiveImages {
    static void checkImage(File file) throws IOException {
        var options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            throw new IOException("Android could not open this image.");
        }
    }

    static Bitmap preview(File file, int maxEdge) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), (decoder, info, unused) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            var size = info.getSize();
            int edge = Math.max(size.getWidth(), size.getHeight());
            if (edge > maxEdge) {
                double ratio = (double) maxEdge / edge;
                decoder.setTargetSize(Math.max(1, (int) (size.getWidth() * ratio)),
                        Math.max(1, (int) (size.getHeight() * ratio)));
            }
        });
    }

    static byte[] forClassification(File file) throws IOException {
        Bitmap bitmap = preview(file, 1600);
        try {
            var output = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                throw new IOException("The image could not be prepared for classification.");
            }
            return output.toByteArray();
        } finally {
            bitmap.recycle();
        }
    }

    private ArchiveImages() {}
}
