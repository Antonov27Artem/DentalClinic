import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.nio.file.*;
import java.util.*;
class ParseJava { public static void main(String[] args) throws Exception {
 var compiler=ToolProvider.getSystemJavaCompiler(); var diags=new DiagnosticCollector<JavaFileObject>();
 try(var fm=compiler.getStandardFileManager(diags,null,null);var paths=Files.walk(Path.of(args[0]))) {
 var files=paths.filter(p->p.toString().endsWith(".java")).toList();
 var task=(JavacTask)compiler.getTask(null,fm,diags,List.of("-proc:none"),null,fm.getJavaFileObjectsFromPaths(files));
 task.parse(); for(var d:diags.getDiagnostics())System.out.println(d);
 long n=diags.getDiagnostics().stream().filter(d->d.getKind()==Diagnostic.Kind.ERROR).count();
 System.out.println("Parsed "+files.size()+" Java files; syntax errors: "+n); if(n!=0)System.exit(1); }
}}
