package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.all.misc.resources.ResourceType
import app.morphe.patches.all.misc.resources.getResourceId
import app.morphe.patches.all.misc.resources.resourceMappingPatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val FOLLOW_DIAG = "Ltv/retwitch/mod/FollowStateLog;"
private const val FOLLOW_MODEL = "Ltv/twitch/android/models/FollowModelResponse;"
private const val RESTRICTIONS = "Ltv/twitch/android/shared/messageinput/impl/chatrestrictions/ChatRestrictionsState;"

private val followLookupErrorFallback = fingerprint {
    parameters("Ljava/lang/Throwable;")
    strings("Value supplied was null")
    returns("V")
}

val retwitchFollowStateDiagnosticsPatch = bytecodePatch(
    name = "ReTwitch follow status diagnostics",
    description = "Records native follow lookup failures and the chat's follow state when chat logging is enabled.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch, resourceMappingPatch)
    execute {
        try {
            val errorId = getResourceId(ResourceType.STRING, "follow_state_fetch_error")
            val errors = mutableListOf<MethodReference>()
            val updates = mutableListOf<MethodReference>()
            classDefForEach { c ->
                for (m in c.methods) {
                    if (m.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/String;", "Ljava/lang/Throwable;") &&
                        AccessFlags.STATIC.isSet(m.accessFlags) && m.returnType == "V" && m.implementation?.instructions?.any {
                            (it as? WideLiteralInstruction)?.wideLiteral == errorId
                        } == true) errors += m
                    if (m.name == "invoke" && m.parameterTypes.size == 1) {
                        val calls = m.implementation?.instructions?.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference } ?: continue
                        if (calls.any { it.definingClass == FOLLOW_MODEL && it.name == "isFollowing" } &&
                            calls.any { it.definingClass == RESTRICTIONS && it.name == "copy\$default" }) updates += m
                    }
                }
            }
            fun method(ref: MethodReference) = mutableClassDefBy(ref.definingClass).methods.single {
                it.name == ref.name && it.parameterTypes == ref.parameterTypes && it.returnType == ref.returnType
            }
            val error = method(errors.single())
            val update = method(updates.single())
            val apply = update.instructions.indexOfFirst { ((it as? ReferenceInstruction)?.reference as? MethodReference)?.let { r ->
                r.definingClass == FOLLOW_MODEL && r.name == "isFollowing"
            } == true } + 1
            val result = update.instructions.elementAt(apply)
            check(result.opcode == Opcode.MOVE_RESULT)
            val state = (result as OneRegisterInstruction).registerA
            // Single.onErrorReturnItem reads its fallback object here, only after the actual source returned an error.
            val fallback = followLookupErrorFallback.method
            val code = fallback.instructions.toList()
            val read = code.indices.single { i ->
                code[i].opcode == Opcode.IGET_OBJECT && code.getOrNull(i + 1)?.opcode == Opcode.IF_NEZ &&
                    ((code[i] as ReferenceInstruction).reference as? FieldReference)?.type == "Ljava/lang/Object;"
            }
            val value = (code[read] as TwoRegisterInstruction).registerA
            check(fallback.implementation!!.registerCount <= 16 && !AccessFlags.STATIC.isSet(fallback.accessFlags))
            fallback.addInstructions(read + 1, "invoke-static {v$value, p1}, $FOLLOW_DIAG->onErrorDefault(Ljava/lang/Object;Ljava/lang/Throwable;)V")
            error.addInstructions(0, "invoke-static/range {p1 .. p1}, $FOLLOW_DIAG->buttonError(Ljava/lang/Throwable;)V")
            update.addInstructions(apply + 1, "invoke-static/range {v$state .. v$state}, $FOLLOW_DIAG->chatResult(Z)V")
            println("[ReTwitch] follow status diagnostics: button error, chat error and displayed follow state")
        } catch (e: Exception) {
            println("[ReTwitch] follow status diagnostics skipped: $e")
        }
    }
}
