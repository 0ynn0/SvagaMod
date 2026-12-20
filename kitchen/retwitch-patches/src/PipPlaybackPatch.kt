package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val MEDIA = "Landroid/media/session/MediaSession;"
private const val PIP_PLAYBACK = "Ltv/retwitch/mod/PipPlayback;"
private const val ACTIONS = "Ltv/retwitch/mod/PipPlayback\$Actions;"
private val sessionConstructor = fingerprint {
    parameters("Landroid/content/Context;", "Ljava/lang/String;")
    returns("V")
    custom { m, _ -> m.name == "<init>" && m.implementation?.instructions?.any {
        val ref = it.getReference<MethodReference>()
        ref?.definingClass == "Landroid/support/v4/media/session/MediaSessionCompat\$Token;" && ref.name == "<init>"
    } == true && m.implementation?.instructions?.any { it.getReference<MethodReference>()?.returnType == MEDIA } == true }
}

val retwitchPipPlaybackPatch = bytecodePatch(
    name = "ReTwitch PiP playback state",
    description = "Refreshes the native play or pause action when the viewer media session changes in PiP.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchPipReplayPatch)
    execute {
        try {
            val init = sessionConstructor.method
            val code = init.instructions.toList()
            val make = code.indices.single { i ->
                val method = code[i].getReference<MethodReference>()
                method?.returnType == MEDIA && method.parameterTypes.map(Any::toString) == listOf("Landroid/content/Context;", "Ljava/lang/String;")
            }
            val tag = (code[make] as FiveRegisterInstruction).registerE
            require(code[make + 1].opcode == Opcode.MOVE_RESULT_OBJECT)
            val platform = (code[make + 1] as OneRegisterInstruction).registerA
            require(platform != tag && platform < 16)

            val build = pipActionsFingerprint.method
            val owner = mutableClassDefBy(build.definingClass)
            val activity = build.instructions.filter { it.opcode == Opcode.IGET_OBJECT }.mapNotNull { it.getReference<FieldReference>() }
                .filter { it.definingClass == owner.type }.distinct().single()
            require(build.implementation!!.registerCount in 4..16 && build.instructions.first().opcode == Opcode.INVOKE_STATIC)
            val bridge = ImmutableMethod(owner.type, "retwitchShowPipPlaying", listOf(ImmutableMethodParameter("Z", null, null)),
                "V", AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value, null, null, MutableMethodImplementation(3)).toMutable()
            bridge.addInstructions(0, """
                const/4 v0, 0x0
                invoke-virtual {p0, p1, v0}, ${owner.type}->${build.name}(ZZ)V
                return-void
            """.trimIndent())
            init.addInstructions(make + 2, "invoke-static {v$platform, v$tag}, $PIP_PLAYBACK->bind(${MEDIA}Ljava/lang/String;)V")
            owner.interfaces.add(ACTIONS)
            owner.methods.add(bridge)
            build.addInstructions(0, """
                iget-object v0, p0, $activity
                invoke-static {p0, v0, p1, p2}, $PIP_PLAYBACK->actions(${ACTIONS}Landroid/app/Activity;ZZ)Z
                move-result p1
            """.trimIndent())
            println("[ReTwitch] PiP playback state: ${init.definingClass} -> ${owner.type}")
        } catch (e: Exception) {
            println("[ReTwitch] PiP playback state skipped: $e")
        }
    }
}
