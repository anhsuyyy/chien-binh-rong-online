import com.badlogic.gdx.Gdx;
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
                FileHandle local = Gdx.files.local(fileName);
                if (local.exists()) {
                    return local;
                }
                return Gdx.files.internal(fileName);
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
            if (this.a(this.a, xm2.ci, xm2.cj)) {
                loadedAny = true;
            }
        }
        if (loadedAny) {
            this.a.finishLoading();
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
        if (!auy.c(resolvedPath)) {
            return false;
        }
        if (!assetManager.isLoaded(resolvedPath, clazz)) {
            assetManager.load(resolvedPath, clazz);
        }
        return true;
    }

    public void c() {
        this.a.update();
    }
}
