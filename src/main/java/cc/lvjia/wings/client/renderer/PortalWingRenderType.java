package cc.lvjia.wings.client.renderer;

import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

public final class PortalWingRenderType {
    public static final Identifier TEXTURE = AbstractEndPortalRenderer.END_PORTAL_LOCATION;

    private static final BooleanSupplier SHADER_PACK_IN_USE = findShaderPackStatus();

    private PortalWingRenderType() {
    }

    public static RenderType get() {
        // Iris replaces vanilla portal geometry with textured entity vertices while shaders are active.
        return SHADER_PACK_IN_USE.getAsBoolean() ? RenderTypes.entitySolid(TEXTURE) : RenderTypes.endPortal();
    }

    private static BooleanSupplier findShaderPackStatus() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Method isShaderPackInUse = api.getMethod("isShaderPackInUse");
            Object instance = api.getMethod("getInstance").invoke(null);
            return () -> {
                try {
                    return (boolean) isShaderPackInUse.invoke(instance);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return () -> false;
        }
    }
}
