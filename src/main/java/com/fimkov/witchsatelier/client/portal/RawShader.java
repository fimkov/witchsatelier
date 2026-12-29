package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * A GL program of the window passes and of the drop's scene, built from {@code shaders/core/<name>.vsh} and {@code .fsh} while the game loads
 * its own shaders, and used directly rather than as a {@link net.minecraft.client.renderer.ShaderInstance}.
 *
 * <p>Both halves matter. Compiled by hand mid-frame, such a program crashed AMD's driver inside
 * {@code glShaderSource}: it is compiled here at the same moment the game compiles its own. And a shader pack skips
 * every {@code ShaderInstance} it does not know (Iris with {@code allowUnknownShaders=false}, as the pack ships it): as
 * one, the punch and the mask never ran under the pack, and every window showed its wall.</p>
 */
public final class RawShader {
    public final int program;
    private final Map<String, Integer> uniforms = new HashMap<>();

    private RawShader(int program) {
        this.program = program;
    }

    /**
     * Builds the program {@code name}, its attributes bound in the order given; null (logged) when it cannot be built.
     * The program it replaces, from an earlier load, is let go.
     */
    public static RawShader load(ResourceProvider resources, RawShader before, String name, String... attributes) {
        return load(resources, before, name, name, attributes);
    }

    /** As above, with the vertex half of another name. */
    public static RawShader load(ResourceProvider resources, RawShader before, String vertex, String name, String[] attributes) {
        if (before != null) GL20.glDeleteProgram(before.program);
        int vs = 0, fs = 0;
        try {
            vs = compile(GL20.GL_VERTEX_SHADER, read(resources, vertex + ".vsh"));
            fs = compile(GL20.GL_FRAGMENT_SHADER, read(resources, name + ".fsh"));
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, vs);
            GL20.glAttachShader(p, fs);
            for (int i = 0; i < attributes.length; i++) GL20.glBindAttribLocation(p, i, attributes[i]);
            GL30.glBindFragDataLocation(p, 0, "fragColor");
            GL20.glLinkProgram(p);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
                String log = GL20.glGetProgramInfoLog(p);
                GL20.glDeleteProgram(p);
                throw new IllegalStateException(log);
            }
            return new RawShader(p);
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.warn("shader {} failed to build", name, t);
            return null;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static String read(ResourceProvider resources, String file) throws IOException {
        ResourceLocation at = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "shaders/core/" + file);
        try (InputStream in = resources.getResourceOrThrow(at).open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int compile(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
            String log = GL20.glGetShaderInfoLog(s);
            GL20.glDeleteShader(s);
            throw new IllegalStateException(log);
        }
        return s;
    }

    /** Where uniform {@code name} is, or -1 when the program has none by that name. */
    public int uniform(String name) {
        return uniforms.computeIfAbsent(name, n -> GL20.glGetUniformLocation(program, n));
    }

    public void use() {
        GlStateManager._glUseProgram(program);
    }
}
