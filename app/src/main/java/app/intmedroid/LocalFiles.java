package app.intmedroid;

import android.content.Context;
import java.io.*;

final class LocalFiles {
    static synchronized File copy(Context context, String asset, String name) throws IOException {
        File destination = new File(context.getFilesDir(), name);
        if (destination.isFile()) return destination;
        File temp = File.createTempFile("prepare-", ".tmp", context.getFilesDir());
        try {
            try (InputStream in = context.getAssets().open(asset);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(temp))) {
                byte[] buf = new byte[262144];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf,0,n);
            }
            if (!temp.renameTo(destination)) throw new IOException("Could not prepare file");
            return destination;
        } finally { temp.delete(); }
    }
    private LocalFiles() {}
}
