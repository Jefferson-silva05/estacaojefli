package pcub3d.tests;

import java.lang.reflect.Field;

import pcub3d.model.Camera;

/** Utilidades de teste: posiciona a câmera diretamente (via reflexão) para cenários determinísticos. */
final class TestSupport {
    private TestSupport() { }

    static void place(Camera cam, double x, double y, char facing) {
        try {
            Camera ref = new Camera(x, y, facing);
            for (String f : new String[]{"x", "y", "dirX", "dirY", "planeX", "planeY"}) {
                Field fld = Camera.class.getDeclaredField(f);
                fld.setAccessible(true);
                fld.setDouble(cam, fld.getDouble(ref));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
