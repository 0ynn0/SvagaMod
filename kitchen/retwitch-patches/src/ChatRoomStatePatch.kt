package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val RESTRICTIONS = "Ltv/twitch/android/shared/messageinput/impl/chatrestrictions/ChatRestrictionsState;"
private const val DISPLAY_TYPE = "Ltv/twitch/android/shared/messageinput/pub/chatrestrictions/ChatRestrictionsDisplayType;"
private val ackArgs = listOf("Ltv/twitch/android/models/Tuid;", "Ljava/lang/String;", "Ljava/lang/String;")

val retwitchChatRoomStatePatch = bytecodePatch(
    name = "ReTwitch chat restriction indicator and own first message",
    description = "Reads active chat modes and marks the viewer's first confirmed message in a channel.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch)
    execute {
        val reducers = mutableListOf<MethodReference>()
        val acknowledgements = mutableListOf<String>()
        classDefForEach { c ->
            for (method in c.methods) {
                if (method.returnType == DISPLAY_TYPE && method.parameterTypes.firstOrNull()?.toString() == RESTRICTIONS
                        && !AccessFlags.STATIC.isSet(method.accessFlags) && method.implementation?.instructions?.any {
                            val call = (it as? ReferenceInstruction)?.reference as? MethodReference
                            call?.definingClass == RESTRICTIONS && call.name == "getApplicableRestrictionReason"
                        } == true) reducers += method
                if (method.name == "toString" && method.implementation?.instructions?.any {
                        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == "ChannelMessageUpdated(channelId="
                    } == true) acknowledgements += c.type
            }
        }
        try {
            val ref = reducers.single()
            val m = mutableClassDefBy(ref.definingClass).methods.single { it.name == ref.name && it.parameterTypes == ref.parameterTypes }
            m.addInstructions(0, "invoke-static/range {p1 .. p1}, Ltv/retwitch/mod/ChatModeIndicator;->onState(Ljava/lang/Object;)V")
            println("[ReTwitch] room chat state: ${ref.definingClass}->${ref.name}")
        } catch (e: Exception) {
            println("[ReTwitch] room chat state skipped: $e")
        }
        try {
            val owner = acknowledgements.single()
            val ctor = mutableClassDefBy(owner).methods.single { it.name == "<init>" && it.parameterTypes.map(CharSequence::toString) == ackArgs }
            ctor.addInstructions(0, "invoke-static/range {p1 .. p3}, Ltv/retwitch/mod/FirstMessageHighlight;->onOwnConfirmed(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)V")
            println("[ReTwitch] own confirmed chat message: $owner")
        } catch (e: Exception) {
            println("[ReTwitch] own confirmed chat message skipped: $e")
        }
    }
}
