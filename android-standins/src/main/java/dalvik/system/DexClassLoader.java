// Yorin stand-in for the Android class of the same name. The extension host runs only the code of an installed,
// signature-checked extension, converted at install: loading more dex code at run time fails with a clear message.
package dalvik.system;

public class DexClassLoader extends ClassLoader {
    public DexClassLoader(String dexPath, String optimizedDirectory, String librarySearchPath, ClassLoader parent) {
        super(parent);
        throw new UnsupportedOperationException(
            "This extension loads code at run time (" + dexPath + "), which the Yorin extension host does not do");
    }
}
