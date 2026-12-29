package app.weeklypot;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.UUID;

/**
 * The transfer pictures: the app's own copies, in its private storage. Other apps can't see them, and they don't
 * depend on the original. Saving a copy as a new JPEG also leaves out the place a photo was taken.
 */
final class Proofs {
    /** Enough for a bank's receipt to stay readable, small enough for any phone to show. */
    private static final int MOST_PIXELS = 12_000_000;

    private final File folder;
    private final File shot;

    Proofs(File files) {
        folder = new File(files, "proofs");
        shot = new File(new File(files, "capture"), "shot.jpg");
    }

    /** Where the camera app puts a new photo until it is copied. */
    File shot() {
        shot.getParentFile().mkdirs();
        return shot;
    }

    File file(String name) {
        return new File(folder, name);
    }

    /** Copies a picture in and returns its file name. Blocks, so call it off the main thread. */
    String copy(ContentResolver resolver, Uri uri) throws IOException {
        File whole = File.createTempFile("picked", null, shot().getParentFile());
        try {
            try (InputStream in = resolver.openInputStream(uri); FileOutputStream out = new FileOutputStream(whole)) {
                if (in == null) throw new IOException("nothing to read");
                byte[] buffer = new byte[65536];
                for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) out.write(buffer, 0, n);
            }
            return keep(whole);
        } finally {
            whole.delete();
        }
    }

    /** Takes in the photo the camera app just made. */
    String keepShot() throws IOException {
        try {
            return keep(shot);
        } finally {
            shot.delete();
        }
    }

    private String keep(File picture) throws IOException {
        Bitmap bitmap = upright(load(picture, MOST_PIXELS), picture);
        folder.mkdirs();
        String name = UUID.randomUUID() + ".jpg";
        File file = file(name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) throw new IOException("not saved");
            out.getFD().sync();
        } catch (IOException e) {
            file.delete();
            throw e;
        }
        return name;
    }

    /** Loads a picture at up to about {@code pixels}. */
    static Bitmap load(File file, int pixels) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("not a picture");
        long size = (long) options.outWidth * options.outHeight;
        options.inSampleSize = 1;
        while (size / ((long) options.inSampleSize * options.inSampleSize) > pixels) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
        if (bitmap == null) throw new IOException("not a picture");
        return bitmap;
    }

    /** Turns a photo the way it was held, and puts white behind anything see-through. */
    private static Bitmap upright(Bitmap bitmap, File file) {
        int turn = 0;
        try {
            switch (new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case ExifInterface.ORIENTATION_ROTATE_90: turn = 90; break;
                case ExifInterface.ORIENTATION_ROTATE_180: turn = 180; break;
                case ExifInterface.ORIENTATION_ROTATE_270: turn = 270; break;
                default: break;
            }
        } catch (IOException e) {
            // A picture without this note is shown as it is.
        }
        if (turn == 0 && !bitmap.hasAlpha()) return bitmap;
        boolean side = turn % 180 != 0;
        Bitmap out = Bitmap.createBitmap(side ? bitmap.getHeight() : bitmap.getWidth(),
                side ? bitmap.getWidth() : bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Matrix place = new Matrix();
        place.postTranslate(-bitmap.getWidth() / 2f, -bitmap.getHeight() / 2f);
        place.postRotate(turn);
        place.postTranslate(out.getWidth() / 2f, out.getHeight() / 2f);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(bitmap, place, null);
        return out;
    }

    void delete(String name) {
        if (name != null) file(name).delete();
    }

    /** Deletes pictures that no entry has, left behind if the phone switched off at a bad moment. */
    void deleteAllBut(Set<String> wanted) {
        String[] names = folder.list();
        if (names == null) return;
        for (String name : names) {
            if (!wanted.contains(name)) delete(name);
        }
    }
}
