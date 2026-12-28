package dev.vibe.fabric.arcade;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Fills a rectangle with smooth round corners inside an arcade context. */
final class RoundedShader {
    private final int program, box;

    RoundedShader() throws IOException {
        int vertex = 0, fragment = 0, linked = 0;
        try {
            vertex = compile(GL20.GL_VERTEX_SHADER, "rounded.vsh");
            fragment = compile(GL20.GL_FRAGMENT_SHADER, "rounded.fsh");
            linked = GL20.glCreateProgram();
            GL20.glAttachShader(linked, vertex);
            GL20.glAttachShader(linked, fragment);
            GL20.glLinkProgram(linked);
            if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
                throw new IOException("Link failed: " + GL20.glGetProgramInfoLog(linked, 8192));
        } catch (IOException failure) {
            if (linked != 0) GL20.glDeleteProgram(linked);
            throw failure;
        } finally {
            if (vertex != 0) GL20.glDeleteShader(vertex);
            if (fragment != 0) GL20.glDeleteShader(fragment);
        }
        program = linked;
        box = GL20.glGetUniformLocation(program, "box");
    }

    private static int compile(int type, String file) throws IOException {
        int shader = GL20.glCreateShader(type);
        try (var stream = RoundedShader.class.getResourceAsStream("/assets/vibe/shaders/arcade/" + file)) {
            if (stream == null) throw new FileNotFoundException(file);
            GL20.glShaderSource(shader, "#version 120\n" + new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            GL20.glCompileShader(shader);
            if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
                throw new IOException("Compile failed for " + file + ": " + GL20.glGetShaderInfoLog(shader, 8192));
            return shader;
        } catch (IOException failure) {
            GL20.glDeleteShader(shader);
            throw failure;
        }
    }

    void bind() { GL20.glUseProgram(program); }
    void box(float halfWidth, float halfHeight, float radius) { GL20.glUniform3f(box, halfWidth, halfHeight, radius); }
}
