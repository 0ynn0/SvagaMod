import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.builder.BuilderInstruction;
import org.jf.dexlib2.builder.MutableMethodImplementation;
import org.jf.dexlib2.builder.instruction.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.reference.*;
import static org.jf.dexlib2.Opcode.*;

/** Twitch 31.9.0. Insert one native switch in the existing My Preferences column. */
public class ChatPreferencesPatch {
    private static final String PREFERENCES = "Legm;->s(Lxs6;Llpi;" +
            "Lkotlin/jvm/functions/Function1;".repeat(5) + "Ln0a;I)V";
    private static final String ROW = "Ltv/retwitch/mod/ChatPreference;";
    private static final String SWITCH = "Legm;->w(Ljava/lang/String;ZLerz;Lkotlin/jvm/functions/Function1;Ln0a;I)V";

    private static String ref(Instruction i) {
        return i instanceof ReferenceInstruction r ? r.getReference().toString() : "";
    }

    private static Method insert(Method original) {
        MutableMethodImplementation code = new MutableMethodImplementation(original.getImplementation());
        List<BuilderInstruction> ins = code.getInstructions();
        // These are the argument registers of the readable-colours switch. The following
        // animated-emotes row overwrites v2..v5 and v7. Keep the composer in v6 intact.
        int at = -1;
        for (int i = 7; i + 7 < ins.size(); i++) {
            if (!(ins.get(i) instanceof RegisterRangeInstruction call) || !SWITCH.equals(ref(ins.get(i)))) continue;
            if (!ref(ins.get(i - 6)).equals("Litu;->READABLE_COLORS:Litu;")) continue;
            if (at != -1 || call.getStartRegister() != 2 || call.getRegisterCount() != 6
                    || !ref(ins.get(i + 2)).equals("Lc1j;->D0(I)V")
                    || !ref(ins.get(i + 7)).equals("Litu;->ANIMATED_EMOTES:Litu;"))
                throw new IllegalStateException("Review chat preference switch layout");
            at = i + 1;
        }
        if (at < 0 || code.getRegisterCount() != 28 || ins.get(at).getLocation().getCodeAddress() != 0x169)
            throw new IllegalStateException("Missing chat preference switch anchor");

        // A replaceable group keeps Compose's slot table balanced as the account changes.
        code.addInstruction(at, new BuilderInstruction11n(CONST_4, 2, 0));
        code.addInstruction(at + 1, new BuilderInstruction35c(INVOKE_VIRTUAL, 2, 6, 2, 0, 0, 0,
                new ImmutableMethodReference("Lc1j;", "v", List.of("Z"), "V")));
        var end = code.newLabelForIndex(at);
        code.addInstruction(at++, new BuilderInstruction31i(CONST, 2, 0x38323c7a));
        code.addInstruction(at++, new BuilderInstruction35c(INVOKE_VIRTUAL, 2, 6, 2, 0, 0, 0,
                new ImmutableMethodReference("Lc1j;", "D0", List.of("I"), "V")));
        code.addInstruction(at++, new BuilderInstruction21c(SGET_OBJECT, 5,
                new ImmutableFieldReference("Lr860;", "a", "Lr860;")));
        code.addInstruction(at++, new BuilderInstruction35c(INVOKE_STATIC, 1, 5, 0, 0, 0, 0,
                new ImmutableMethodReference(ROW, "row", List.of("Ljava/lang/Object;"), ROW)));
        code.addInstruction(at++, new BuilderInstruction11x(MOVE_RESULT_OBJECT, 5));
        code.addInstruction(at++, new BuilderInstruction21t(IF_EQZ, 5, end));
        code.addInstruction(at++, new BuilderInstruction22c(IGET_OBJECT, 2, 5,
                new ImmutableFieldReference(ROW, "title", "Ljava/lang/String;")));
        code.addInstruction(at++, new BuilderInstruction22c(IGET_BOOLEAN, 3, 5,
                new ImmutableFieldReference(ROW, "checked", "Z")));
        code.addInstruction(at++, new BuilderInstruction21c(SGET_OBJECT, 4,
                new ImmutableFieldReference("Ltip;", "MIDDLE", "Ltip;")));
        code.addInstruction(at++, new BuilderInstruction35c(INVOKE_VIRTUAL, 1, 4, 0, 0, 0, 0,
                new ImmutableMethodReference("Ltip;", "getShape", List.of(), "Lerz;")));
        code.addInstruction(at++, new BuilderInstruction11x(MOVE_RESULT_OBJECT, 4));
        code.addInstruction(at++, new BuilderInstruction11n(CONST_4, 7, 0));
        code.addInstruction(at, new BuilderInstruction3rc(INVOKE_STATIC_RANGE, 2, 6,
                new ImmutableMethodReference("Legm;", "w", List.of("Ljava/lang/String;", "Z", "Lerz;",
                        "Lkotlin/jvm/functions/Function1;", "Ln0a;", "I"), "V")));

        return new ImmutableMethod(original.getDefiningClass(), original.getName(), original.getParameters(),
                original.getReturnType(), original.getAccessFlags(), original.getAnnotations(),
                original.getHiddenApiRestrictions(), code);
    }

    public static void main(String[] args) throws Exception {
        DexFile input = DexFileFactory.loadDexFile(new File(args[0]), Opcodes.forApi(26));
        List<ClassDef> classes = new ArrayList<>();
        int count = 0;
        for (ClassDef cls : input.getClasses()) {
            if (!cls.getType().equals("Legm;")) {
                classes.add(cls);
                continue;
            }
            List<Method> methods = new ArrayList<>();
            for (Method method : cls.getMethods()) {
                if (method.toString().equals(PREFERENCES)) {
                    method = insert(method);
                    count++;
                }
                methods.add(method);
            }
            classes.add(new ImmutableClassDef(cls.getType(), cls.getAccessFlags(), cls.getSuperclass(),
                    cls.getInterfaces(), cls.getSourceFile(), cls.getAnnotations(), cls.getFields(), methods));
        }
        if (count != 1) throw new IllegalStateException("Expected one My Preferences column");
        DexFileFactory.writeDexFile(args[1], new ImmutableDexFile(input.getOpcodes(), classes));
    }
}
