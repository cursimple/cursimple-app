import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.compose.ui.graphics.vector.PathNode;
import androidx.compose.ui.graphics.vector.PathParser;
import androidx.compose.ui.graphics.vector.VectorKt;
import androidx.compose.ui.graphics.vector.VectorNode;
import androidx.compose.ui.graphics.vector.VectorPath;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Convert the extended Material icons used by the app into cached ImageVector properties. */
class GenerateMaterialIcons {
    static final String PACKAGE = "androidx.compose.material.icons.";
    static final String[] STYLES = {"Rounded", "Outlined", "AutoMirrored.Rounded", "AutoMirrored.Outlined"};
    static final Pattern REFERENCE = Pattern.compile("\\bIcons\\.((?:AutoMirrored\\.)?\\w+)\\.(\\w+)");
    static final Pattern IMPORT = Pattern.compile("(?m)^import " + Pattern.quote(PACKAGE) + "([a-z.]+)\\.(\\w+)");
    static final Pattern NAME = Pattern.compile("\\b[A-Z]\\w*\\b");

    public static void main(String[] args) throws Exception {
        Path output = Files.createDirectories(Path.of(args[0]));
        Set<String> used = new TreeSet<>();
        for (int i = 1; i < args.length; i++) {
            try (var files = Files.walk(Path.of(args[i]))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".kt")).toList()) {
                    String source = Files.readString(file);
                    if (!source.contains(PACKAGE)) continue;
                    IMPORT.matcher(source).results().forEach(m -> used.add(m.group(1) + "." + m.group(2)));
                    REFERENCE.matcher(source).results().forEach(m ->
                        used.add(m.group(1).toLowerCase(Locale.ROOT) + "." + m.group(2)));
                    // Also support unqualified references inside with(Icons.Rounded) { ... }.
                    for (String style : STYLES) {
                        String prefix = style.toLowerCase(Locale.ROOT) + ".";
                        if (source.contains("import " + PACKAGE + prefix + "*") && source.contains("with(Icons." + style + ")")) {
                            NAME.matcher(source).results().forEach(m -> used.add(prefix + m.group()));
                        }
                    }
                }
            }
        }
        var core = Class.forName(PACKAGE + "Icons").getProtectionDomain().getCodeSource().getLocation();
        int count = 0;
        for (String style : STYLES) {
            String prefix = style.toLowerCase(Locale.ROOT) + ".";
            String pkg = PACKAGE + style.toLowerCase(Locale.ROOT);
            var receiver = Class.forName(PACKAGE + "Icons$" + style.replace('.', '$'));
            var result = new StringBuilder("// Generated from AndroidX Material Icons (Apache-2.0).\npackage " + pkg + "\n\n")
                .append("import androidx.compose.material.icons.Icons\n")
                .append("import androidx.compose.ui.graphics.vector.ImageVector\n")
                .append("import com.x500x.cursimple.feature.plugin.ui.materialVector\n\n");
            for (String key : used) {
                if (!key.startsWith(prefix)) continue;
                String name = key.substring(prefix.length());
                String className = PACKAGE + key + "Kt";
                if (ClassLoader.getSystemResource(className.replace('.', '/') + ".class") == null) continue;
                Class<?> owner = Class.forName(className);
                if (owner.getProtectionDomain().getCodeSource().getLocation().equals(core)) continue;
                ImageVector icon = (ImageVector) owner.getMethod("get" + name, receiver)
                    .invoke(null, receiver.getField("INSTANCE").get(null));
                var paths = new StringJoiner(", ");
                for (VectorNode node : icon.getRoot()) paths.add("\"" + encode((VectorPath) node) + "\"");
                result.append("private var cached").append(name).append(": ImageVector? = null\n")
                    .append("val Icons.").append(style).append('.').append(name).append(": ImageVector\n")
                    .append("    get() = cached").append(name).append(" ?: materialVector(\"").append(icon.getName())
                    .append("\", ").append(icon.getAutoMirror()).append(", ").append(paths)
                    .append(").also { cached").append(name).append(" = it }\n\n");
                count++;
            }
            Path directory = Files.createDirectories(output.resolve(pkg.replace('.', '/')));
            Files.writeString(directory.resolve("CompactIcons.kt"), result);
        }
        if (count == 0) throw new IllegalStateException("No extended Material icons found");
        System.out.println("Generated " + count + " extended Material icons");
    }

    // Kotlin value-class accessors have a compiler-specific suffix on the JVM.
    static final Method FILL = Arrays.stream(VectorPath.class.getMethods())
        .filter(m -> m.getName().startsWith("getPathFillType-")).findFirst().orElseThrow();

    static String encode(VectorPath path) throws Exception {
        StringBuilder data = new StringBuilder();
        for (PathNode node : path.getPathData()) {
            String type = node.getClass().getSimpleName();
            char op = switch (type.startsWith("Relative") ? type.substring(8) : type) {
                case "MoveTo" -> 'M'; case "LineTo" -> 'L'; case "Close" -> 'Z';
                case "HorizontalTo" -> 'H'; case "VerticalTo" -> 'V'; case "ArcTo" -> 'A';
                case "CurveTo" -> 'C'; case "ReflectiveCurveTo" -> 'S';
                case "QuadTo" -> 'Q'; case "ReflectiveQuadTo" -> 'T';
                default -> throw new IllegalArgumentException(type);
            };
            data.append(type.startsWith("Relative") ? Character.toLowerCase(op) : op);
            int arity = switch (op) {
                case 'Z' -> 0; case 'V', 'H' -> 1; case 'Q', 'S' -> 4; case 'C' -> 6; case 'A' -> 7;
                default -> 2;
            };
            for (int i = 1; i <= arity; i++) {
                if (i > 1) data.append(' ');
                Object value = node.getClass().getMethod("component" + i).invoke(node);
                if (value instanceof Boolean flag) data.append(flag ? '1' : '0');
                else {
                    String number = value.toString();
                    data.append(number, 0, number.endsWith(".0") ? number.length() - 2 : number.length());
                }
            }
        }
        if (!new PathParser().parsePathString(data.toString()).toNodes().equals(path.getPathData())) {
            throw new IllegalStateException("Material path did not round-trip: " + data);
        }
        return ((int) FILL.invoke(path) == VectorKt.getDefaultFillType() ? "" : "!") + data;
    }
}
