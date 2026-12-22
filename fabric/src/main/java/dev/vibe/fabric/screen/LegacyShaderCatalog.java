package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Loads Legacy fragment shaders through RenderPearl on either graphics backend. */
final class LegacyShaderCatalog {
    static final Path FOLDER = FabricLoader.getInstance().getGameDir().resolve("vibe/shader");
    private static final String RESOURCE = "/assets/vibe/shader/";
    private static final long FILE_LIMIT = 256 * 1024;
    private static final Pattern UNIFORM = Pattern.compile("\\buniform\\s+(float|vec[234]|sampler2D)\\s+(\\w+)\\s*;");
    private static final Pattern OUTPUT = Pattern.compile("(?m)^\\s*(?:layout\\s*\\(.*?\\)\\s*)?out\\s+vec4\\s+(\\w+)\\s*;");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(");
    private static final Pattern SURFACE = Pattern.compile("\\bvarying\\s+vec2\\s+surfacePosition\\s*;");
    private static final Pattern COMMENTS = Pattern.compile("/\\*[\\s\\S]*?\\*/|//[^\\r\\n]*");
    private static final Pattern TANH = Pattern.compile("\\bfloat\\s+tanh\\s*\\(");
    private static final Pattern DECLARATION = Pattern.compile(
            "(?m)(?:^|(?<=[;{}]))[ \\t]*(?:(?:lowp|mediump|highp)\\s+)?(float|int|uint|bool|[iub]?vec[234]|mat[234])\\s+(?=\\w+\\s*[,;=])");
    private static final Pattern STRUCT = Pattern.compile("\\bstruct\\b[^{;]*\\{[^}]*}");
    private static final List<String> BUNDLED = bundled();
    private static final Identifier TRIANGLE = Identifier.withDefaultNamespace("core/screentriangle");
    private static ResourceManager includeResources;
    private static Map<Identifier, ShaderSource.CachedIncludeSource> includes = Map.of();

    private LegacyShaderCatalog() { }

    static List<String> names() {
        var names = new LinkedHashSet<>(BUNDLED);
        if (Files.isDirectory(FOLDER)) {
            try (var files = Files.list(FOLDER)) {
                files.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                        .filter(LegacyShaderCatalog::valid).limit(128).forEach(names::add);
            } catch (IOException ignored) { }
        }
        return names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    static String importFile(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".frag") || lower.endsWith(".glsl") || lower.endsWith(".fsh"))
                || !Files.isRegularFile(file) || Files.size(file) > FILE_LIMIT) {
            throw new IOException("Choose a fragment shader smaller than 256 KB.");
        }
        String stem = fileName.substring(0, fileName.lastIndexOf('.')).replaceAll("[^a-zA-Z0-9._ -]", "_");
        String name = stem + ".frag";
        validateName(name);
        Files.createDirectories(FOLDER);
        Path target = FOLDER.resolve(name);
        if (!Files.isSameFile(file.getParent(), FOLDER)) {
            if (BUNDLED.contains(name) || Files.exists(target)) throw new IOException("A shader with this name already exists.");
            Files.copy(file, target);
        } else if (!file.equals(target)) {
            Files.copy(file, target);
        }
        return name;
    }

    static String fragment(String name) throws IOException {
        validateName(name);
        Path custom = FOLDER.resolve(name);
        if (Files.isRegularFile(custom)) {
            if (Files.size(custom) > FILE_LIMIT) throw new IOException("This shader is too large.");
            return adapt(Files.readString(custom));
        }
        try (var in = LegacyShaderCatalog.class.getResourceAsStream(RESOURCE + name)) {
            if (in == null) throw new IOException("This shader was removed.");
            return adapt(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    static ShaderSource sources(Identifier fragmentId, String fragment) throws IOException {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        if (includeResources != resources) {
            includes = ShaderManager.listAllIncludes(resources);
            includeResources = resources;
        }
        Map<Identifier, ShaderSource.CachedIncludeSource> resolvedIncludes = includes;
        String vertex;
        try (var reader = resources.openAsReader(
                TRIANGLE.withPath(path -> "shaders/" + path + ".vsh"))) {
            StringBuilder output = new StringBuilder();
            char[] chars = new char[512];
            for (int count; (count = reader.read(chars)) >= 0;) output.append(chars, 0, count);
            vertex = output.toString();
        }
        return new ShaderSource() {
            @Override public String getShader(Identifier id, ShaderType type) {
                return id.equals(fragmentId) ? fragment : id.equals(TRIANGLE) ? vertex : null;
            }
            @Override public CachedIncludeSource getInclude(Identifier id) { return resolvedIncludes.get(id); }
            @Override public void close() { }
        };
    }

    static String adapt(String source) {
        source = COMMENTS.matcher(source).replaceAll(comment -> " " + comment.group().replaceAll("[^\\r\\n]", ""));
        source = source.replaceAll("(?m)^[ \\t]*#(?:version|extension)[^\\r\\n]*", "");
        if (TANH.matcher(source).find()) source = source.replaceAll("\\btanh\\b", "vibeLegacyTanh");
        var declarations = new StringBuilder();
        Matcher variables = UNIFORM.matcher(source);
        while (variables.find()) {
            String type = variables.group(1), name = variables.group(2);
            if (type.equals("sampler2D")) {
                // Legacy's optional backbuffer sampler is unbound on the first frame.
                source = source.replaceAll("\\btexture(?:2D)?\\s*\\(\\s*" + Pattern.quote(name) + "\\s*,", "vibeEmptyTexture(");
                continue;
            }
            String expression = switch (name) {
                case "time", "iTime" -> "TargetSizeTime.z";
                case "resolution" -> "TargetSizeTime.xy";
                case "iResolution" -> type.equals("vec3") ? "vec3(TargetSizeTime.xy, 1.0)" : "TargetSizeTime.xy";
                case "mouse" -> "Pointer.xy";
                case "iMouse" -> type.equals("vec4") ? "Pointer" : "Pointer.xy";
                case "themeAccent" -> "Accent.rgb";
                case "themeBackground" -> "vec3(0.022, 0.033, 0.057)";
                default -> type + "(0)";
            };
            // Initialized in place, because global initializers further down may read them.
            declarations.append(type).append(' ').append(name).append(" = ").append(expression).append(";\n");
        }
        source = UNIFORM.matcher(source).replaceAll("");
        var surface = SURFACE.matcher(source);
        if (surface.find()) {
            source = surface.replaceAll("");
            declarations.append("#define surfacePosition (vibeCoords().xy / TargetSizeTime.xy * 2.0 - 1.0)\n");
        }
        Matcher output = OUTPUT.matcher(source);
        if (output.find()) {
            String name = output.group(1);
            source = output.replaceFirst("").replaceAll("\\b" + Pattern.quote(name) + "\\b", "vibeColor");
        }
        source = source.replace("gl_FragColor", "vibeColor").replace("gl_FragCoord", "vibeCoords()");
        boolean hasMain = MAIN.matcher(source).find();
        if (hasMain) source = MAIN.matcher(source).replaceFirst("void vibeLegacyMain(");
        else {
            provideAlias(source, declarations, "iTime", "TargetSizeTime.z");
            provideAlias(source, declarations, "iResolution", "vec3(TargetSizeTime.xy, 1.0)");
            provideAlias(source, declarations, "iMouse", "Pointer");
        }
        source = zeroInitialize(source);
        return """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                layout(std140) uniform Backdrop { vec4 TargetSizeTime; vec4 Pointer; vec4 Accent; };
                layout(location = 0) out vec4 vibeColor;
                vec4 vibeCoords() { return gl_FragCoord; }
                vec4 vibeEmptyTexture(vec2 uv) { return vec4(0.0, 0.0, 0.0, 1.0); }
                """ + declarations + source + "\nvoid main() {\nvibeColor = vec4(0.0);\n"
                + (hasMain ? "vibeLegacyMain();" : "mainImage(vibeColor, vibeCoords().xy);") + "\n}\n";
    }

    /** OpenGL drivers hand out zeroed variables and Legacy shaders rely on it. Vulkan leaves them undefined. */
    static String zeroInitialize(String source) {
        var structs = STRUCT.matcher(source).results().toList();
        var result = new StringBuilder();
        int copied = 0;
        Matcher declaration = DECLARATION.matcher(source);
        while (declaration.find()) {
            int start = declaration.start(1);
            if (start < copied || structs.stream().anyMatch(body -> start > body.start() && start < body.end())) continue;
            String zero = " = " + declaration.group(1) + "(0)";
            var statement = new StringBuilder();
            int depth = 0, from = declaration.end(), i = from;
            boolean assigned = false;
            for (; i < source.length(); i++) {
                char c = source.charAt(i);
                if (c == '(' || c == '[' || c == '{') depth++;
                else if (c == ')' || c == ']' || c == '}') depth--;
                if (depth < 0) break;
                // Arrays keep their declaration: they have no short zero value.
                if (c == '=' || c == '[' && !assigned) assigned = true;
                if (depth == 0 && (c == ',' || c == ';')) {
                    statement.append(source, from, i).append(assigned ? "" : zero).append(c);
                    from = i + 1;
                    assigned = false;
                    if (c == ';') break;
                }
            }
            // A parameter list that spans lines is not a declaration.
            if (depth != 0 || i >= source.length()) continue;
            result.append(source, copied, declaration.end()).append(statement);
            copied = i + 1;
        }
        return result.append(source, copied, source.length()).toString();
    }

    private static void provideAlias(String source, StringBuilder declarations, String name, String expression) {
        if (declarations.indexOf(" " + name + " = ") < 0
                && !Pattern.compile("(?m)^\\s*#define\\s+" + name + "\\b").matcher(source).find()) {
            declarations.append("#define ").append(name).append(' ').append(expression).append('\n');
        }
    }

    private static boolean valid(String name) {
        return name.length() <= 160 && name.toLowerCase(Locale.ROOT).endsWith(".frag") && !name.contains("/") && !name.contains("\\");
    }

    private static void validateName(String name) throws IOException {
        if (!valid(name)) throw new IOException("Choose a shader with a valid file name.");
    }

    private static List<String> bundled() {
        try (var stream = LegacyShaderCatalog.class.getResourceAsStream(RESOURCE + "presets.txt")) {
            if (stream == null) return List.of("prestige.frag");
            try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                return reader.lines().filter(LegacyShaderCatalog::valid).toList();
            }
        } catch (IOException error) { return List.of("prestige.frag"); }
    }
}
