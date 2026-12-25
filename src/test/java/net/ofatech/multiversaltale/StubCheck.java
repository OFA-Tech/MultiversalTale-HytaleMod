package net.ofatech.multiversaltale;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * Run by the build, once for each mod we have stubs of: compares them with the real classes, from the jar named in
 * HELIXCORE_JAR or TECHNICALCORE_JAR, or else from the checkout beside ours. The checkout is only read: what it takes to compile goes into our own build folder.
 */
public final class StubCheck {

    private StubCheck() {}

    public static void main(String[] args) throws Exception {
        Path stubs = Path.of(args[0]);
        Path checkout = Path.of(args[1]).toAbsolutePath().normalize();
        Path out = Path.of(args[2]);
        String mod = args[3];
        String variable = mod.toUpperCase(java.util.Locale.ROOT) + "_JAR";
        String theirPackage = "net.ofatech." + mod.toLowerCase(java.util.Locale.ROOT) + ".";
        List<String> names = classes(stubs).stream()
                .filter(name -> name.startsWith(theirPackage))
                .toList();
        String jar = System.getenv(variable);
        Path real;
        if (jar != null && Files.isRegularFile(Path.of(jar))) {
            real = Path.of(jar);
        } else if (Files.isDirectory(checkout.resolve("src/main/java"))) {
            real = compiled(checkout.resolve("src/main/java"), names, out);
        } else {
            real = null;
        }
        if (real == null) {
            System.out.println(mod + " stubs: CHECK SKIPPED, no " + mod + " jar (" + variable + ") or checkout ("
                    + checkout + ") that compiles here. The stubs are NOT verified.");
            return;
        }
        List<String> wrong = new ArrayList<>();
        try (var ours = new URLClassLoader(url(stubs), ClassLoader.getPlatformClassLoader());
                var theirs = new URLClassLoader(url(real), StubCheck.class.getClassLoader())) {
            for (String name : names) {
                try {
                    wrong.addAll(misfits(ours.loadClass(name), theirs.loadClass(name)));
                } catch (ClassNotFoundException | LinkageError e) {
                    wrong.add(name + " is not there: " + e);
                }
            }
        }
        if (!wrong.isEmpty()) {
            throw new IllegalStateException(mod + " stubs do not fit " + real + ":\n" + String.join("\n", wrong));
        }
        System.out.println(mod + " stubs: " + names.size() + " types fit " + (jar == null ? checkout : real));
    }

    /** What the stub promises and the real class does not keep. */
    static List<String> misfits(Class<?> stub, Class<?> real) {
        List<String> wrong = new ArrayList<>();
        if (stub.isInterface() != real.isInterface()) {
            wrong.add(stub.getName() + " is " + (real.isInterface() ? "an interface" : "a class") + " there");
        }
        for (Method method : stub.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())
                    || method.isSynthetic()
                    || List.of("equals", "hashCode", "toString").contains(method.getName())) {
                continue;
            }
            boolean fits = Stream.of(real.getMethods())
                    .anyMatch(other -> signature(other).equals(signature(method)));
            if (!fits) {
                wrong.add(stub.getName() + " has no " + signature(method));
            }
        }
        return wrong;
    }

    private static String signature(Method method) {
        return (Modifier.isStatic(method.getModifiers()) ? "static " : "")
                + method.getGenericReturnType().getTypeName() + " " + method.getName()
                + Arrays.toString(Stream.of(method.getGenericParameterTypes())
                        .map(java.lang.reflect.Type::getTypeName)
                        .toArray());
    }

    private static List<String> classes(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(file -> file.toString().endsWith(".class"))
                    .map(file -> folder.relativize(file).toString())
                    .map(file ->
                            file.substring(0, file.length() - ".class".length()).replace(File.separatorChar, '.'))
                    .sorted()
                    .toList();
        }
    }

    /** Null if their sources do not compile here. */
    private static Path compiled(Path sources, List<String> names, Path out) throws IOException {
        // Nothing from an earlier run may stand in for a type they have since removed.
        if (Files.exists(out)) {
            try (Stream<Path> old = Files.walk(out)) {
                old.sorted(java.util.Comparator.reverseOrder())
                        .forEach(file -> file.toFile().delete());
            }
        }
        Files.createDirectories(out);
        List<String> arguments = new ArrayList<>(List.of(
                "-proc:none",
                "-nowarn",
                "-d",
                out.toString(),
                "-sourcepath",
                sources.toString(),
                "-classpath",
                System.getProperty("java.class.path")));
        names.stream()
                .filter(name -> !name.contains("$"))
                .map(name -> sources.resolve(name.replace('.', '/') + ".java"))
                .filter(Files::exists)
                .forEach(file -> arguments.add(file.toString()));
        int result = ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new));
        return result == 0 ? out : null;
    }

    private static URL[] url(Path path) throws IOException {
        return new URL[] {path.toUri().toURL()};
    }
}
