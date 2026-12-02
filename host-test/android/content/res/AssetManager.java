package android.content.res;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;

/**
 * Host-only stub of android.content.res.AssetManager: serves the app-web/assets
 * tree from a plain directory so the REAL LocalHttpServer.java runs off-device
 * with byte-identical request/response handling.
 */
public class AssetManager {
    private final File root;

    public AssetManager(File root) {
        this.root = root;
    }

    public InputStream open(String path) throws FileNotFoundException {
        File f = new File(root, path);
        if (!f.isFile()) {
            throw new FileNotFoundException(path);
        }
        return fileStream(f);
    }

    private static InputStream fileStream(File f) throws FileNotFoundException {
        return new FileInputStream(f);
    }
}