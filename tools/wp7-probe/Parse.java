// SPDX-License-Identifier: GPL-3.0-only
import com.sun.source.util.JavacTask;
import java.util.Arrays;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** Parse both Android source selections on the host without resolving Android APIs. */
public final class Parse {
    public static void main(String[] paths) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, files, diagnostics,
                    Arrays.asList("--release", "8", "-proc:none"), null,
                    files.getJavaFileObjectsFromStrings(Arrays.asList(paths)));
            int count = 0;
            for (Object ignored : task.parse()) count++;
            for (Diagnostic<?> d : diagnostics.getDiagnostics())
                if (d.getKind() == Diagnostic.Kind.ERROR) throw new AssertionError(d);
            if (count == 0 || count != paths.length) throw new AssertionError("Missing Java sources");
            System.out.println("Parsed " + count + " Android sources, syntax only");
        }
    }
}
