import java.io.*;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.writer.pool.DexPool;
import org.jf.dexlib2.writer.io.FileDataStore;

/** Only substitute classes present in the fingerprinted input and keep all other definitions. */
class Merge {
 public static void main(String[] args)throws Exception {
  final Opcodes api=Opcodes.forApi(28);
  DexFile source=DexFileFactory.loadDexFile(args[0],api);
  DexFile changes=DexFileFactory.loadDexFile(args[1],api);
  Map<String,ClassDef> edited=new HashMap<>();
  for(ClassDef c:changes.getClasses())edited.put(c.getType(),c);
  DexPool pool=new DexPool(api);
  for(ClassDef c:source.getClasses()){
   ClassDef item=edited.remove(c.getType());
   pool.internClass(item==null?c:item);
  }
  if(!edited.isEmpty())throw new IllegalStateException("Unknown class");
  FileDataStore result=new FileDataStore(new File(args[2]));
  try{pool.writeTo(result);}finally{result.close();}
 }
}
