import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.assets.loaders.FileHandleResolver;
import com.badlogic.gdx.files.FileHandle;

public class aef {
    private static aef b;
    private boolean c;
    public final AssetManager a;

    private static FileHandleResolver createLayeredResolver() {
        return new FileHandleResolver() {
            @Override
            public FileHandle resolve(String fileName) {
                FileHandle resolved = auy.f(fileName);
                if (resolved != null && resolved.exists()) {
                    return resolved;
                }
                return com.badlogic.gdx.Gdx.files.internal(fileName);
            }
        };
    }

    public static aef a() {
        if (b == null) {
            b = new aef();
        }
        return b;
    }

    private aef() {
        this.a = new AssetManager(createLayeredResolver());
        this.d();
    }

    private void d() {
        boolean loadedAny = false;
        for (xm xm2 : xm.values()) {
            try {
                if (this.a(this.a, xm2.ci, xm2.cj)) {
                    loadedAny = true;
                }
            } catch (Throwable t) {
                System.err.println("[aef] Skip sound load warning (" + xm2 + "): " + t);
            }
        }
        if (loadedAny) {
            try {
                if (this.a.contains(xm.a.ci, xm.a.cj)) {
                    this.a.finishLoadingAsset(xm.a.ci);
                }
            } catch (Throwable t) {
                System.err.println("[aef] finishLoadingAsset warning: " + t);
            }
        }
        this.c = loadedAny && auy.hasCoreResources();
    }

    public void b() {
        if (this.c) {
            return;
        }
        this.d();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean a(AssetManager assetManager, String string, Class clazz) {
        String resolvedPath = auy.e(string);
        FileHandle fh = auy.f(resolvedPath);
        if (fh == null || !fh.exists()) {
            return false;
        }
        if (!assetManager.isLoaded(resolvedPath, clazz)) {
            assetManager.load(resolvedPath, clazz);
        }
        return true;
    }

    public void c() {
        try {
            this.a.update(10);
        } catch (Throwable ignored) {}
    }
}
