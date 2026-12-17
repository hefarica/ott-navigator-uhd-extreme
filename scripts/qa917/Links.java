import java.io.*;
import java.util.zip.*;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;

/** Link all app, Guava and Media3 method and field references from DEX7 and all incoming hooks. */
class Links {
    static final String OWN="Lcristal/krystal/";
    static final Map<String,ClassDef> defs=new HashMap<>();
    static int methods,fields,hooks;
    static boolean relevant(String owner){
        return owner.startsWith(OWN)||owner.startsWith("Lcom/hfrc/")||
            owner.startsWith("Landroidx/media3/")||owner.startsWith("Lcom/google/common/");
    }
    static boolean resolves(String owner,String desc,boolean isField,boolean isStatic,Set<String> seen){
        if(owner==null||!seen.add(owner))return false;
        ClassDef c=defs.get(owner);
        if(c==null)return false;
        if(isField){
            for(Field f:c.getFields())if(f.toString().equals(owner+desc)&&((f.getAccessFlags()&8)!=0)==isStatic)return true;
        }else{
            for(Method m:c.getMethods())if(m.toString().equals(owner+desc)&&((m.getAccessFlags()&8)!=0)==isStatic)return true;
        }
        if(resolves(c.getSuperclass(),desc,isField,isStatic,seen))return true;
        for(String base:c.getInterfaces())if(resolves(base,desc,isField,isStatic,seen))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        Set<String> errors=new TreeSet<>();
        try(ZipFile z=new ZipFile(args[0])){
            for(ZipEntry e:Collections.list(z.entries()))if(e.getName().matches("classes[0-9]*[.]dex")){
                DexBackedDexFile dex=new DexBackedDexFile(Opcodes.forApi(28),z.getInputStream(e).readAllBytes());
                for(ClassDef c:dex.getClasses())if(relevant(c.getType()))defs.put(c.getType(),c);
            }
        }
        for(ClassDef c:defs.values()){
            boolean source=c.getType().startsWith(OWN);
            if(!source&&!c.getType().startsWith("Lcom/hfrc/"))continue;
            for(Method m:c.getMethods()){
                if(m.getImplementation()==null)continue;
                for(Instruction ins:m.getImplementation().getInstructions()){
                    if(!(ins instanceof ReferenceInstruction))continue;
                    Reference r=((ReferenceInstruction)ins).getReference();
                    boolean field=r instanceof FieldReference;
                    if(!field&&!(r instanceof MethodReference))continue;
                    String name=field?((FieldReference)r).getDefiningClass():((MethodReference)r).getDefiningClass();
                    if(!relevant(name)||(!source&&!name.startsWith(OWN)))continue;
                    if(!source)hooks++;
                    if(field)fields++;else methods++;
                    String op=ins.getOpcode().name();
                    boolean stat=op.startsWith("INVOKE_STATIC")||op.startsWith("SGET")||op.startsWith("SPUT");
                    String desc=r.toString().substring(name.length());
                    if(!resolves(name,desc,field,stat,new HashSet<>()))errors.add(r.toString());
                }
            }
        }
        if(!errors.isEmpty()||hooks<8)throw new IllegalStateException("Missing links "+errors+" hooks="+hooks);
        System.out.println("PASS static linkage, calls="+methods+" fields="+fields+" incoming="+hooks);
    }
}
