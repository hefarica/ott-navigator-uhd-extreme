import java.io.*;
import java.util.zip.*;
import java.util.*;
import jdk.internal.org.objectweb.asm.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;

/** Generate compile-only JVM signatures from this exact release, never packaged. */
public final class Headers {
 static String n(String d) {return d==null?null:d.substring(1,d.length()-1);}
 public static void main(String[] args) throws Exception {
  try(ZipFile zip=new ZipFile(args[0]); ZipOutputStream jar=new ZipOutputStream(new FileOutputStream(args[1]))) {
   for(ZipEntry e: Collections.list(zip.entries())) if(e.getName().matches("classes[0-9]*[.]dex")){
    DexBackedDexFile dex=new DexBackedDexFile(Opcodes2(),zip.getInputStream(e).readAllBytes());
    for(ClassDef c:dex.getClasses()){
     String name=n(c.getType());
     if(!name.startsWith("androidx/media3/")&&!name.startsWith("com/hfrc/ottnavigator/")&&!name.startsWith("com/google/common/"))continue;
     ClassWriter cw=new ClassWriter(0);
     cw.visit(52,c.getAccessFlags() & 0xffff,name,null,n(c.getSuperclass()),c.getInterfaces().stream().map(Headers::n).toArray(String[]::new));
     for(Field f:c.getFields())cw.visitField(f.getAccessFlags() & 65535,f.getName(),f.getType(),null,null).visitEnd();
     for(Method m:c.getMethods())if(!m.getName().equals("<clinit>"))
      cw.visitMethod(m.getAccessFlags() & 65535,m.getName(),"("+String.join("",m.getParameterTypes())+")"+m.getReturnType(),null, (name.endsWith("/DataSource")||name.endsWith("/DataReader")) && m.getName().matches("read|open|close")?new String[]{"java/io/IOException"}:null).visitEnd();
     cw.visitEnd();jar.putNextEntry(new ZipEntry(name+".class"));jar.write(cw.toByteArray());jar.closeEntry();
    }
   }
  }
 }
 static org.jf.dexlib2.Opcodes Opcodes2(){return org.jf.dexlib2.Opcodes.forApi(34);}
}
