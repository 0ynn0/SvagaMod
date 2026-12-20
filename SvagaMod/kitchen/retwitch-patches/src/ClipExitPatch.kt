package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

val retwitchClipExitPatch = bytecodePatch(
    name = "ReTwitch stop closed clips",
    description = "Pauses the outgoing clip's own player as soon as its viewer is removed.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch)
    execute {
        try {
            val fragment = mutableClassDefBy("Ltv/twitch/android/shared/clip/player/ClipPlayerFragment;")
            val getterRef = fragment.methods.single { it.name == "onPause" && it.parameterTypes.isEmpty() }
                .instructions.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
                .single { it.definingClass == fragment.type && it.parameterTypes.isEmpty() && it.returnType.startsWith("L") }
            val getter = fragment.methods.single { it.name == getterRef.name && it.parameterTypes.isEmpty() }
            val presenter = getter.instructions.mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
                .single { it.definingClass == fragment.type && it.type == getterRef.returnType }
            val owner = mutableClassDefBy(presenter.type)
            check(owner.methods.any {
                it.parameterTypes.map(CharSequence::toString) == listOf("Ltv/twitch/android/models/clips/ClipModel;") &&
                        it.returnType == "Ltv/twitch/android/models/clips/ClipAsset;"
            })
            // Its destroy method delegates to the same clip playback presenter. That presenter's pause also cancels its pending start.
            val destroy = owner.methods.single { it.name == "onDestroy" && it.parameterTypes.isEmpty() }
            val code = destroy.instructions.toList()
            val index = code.indices.single { i -> code[i].opcode == Opcode.IGET_OBJECT &&
                    (code.getOrNull(i + 1) as? ReferenceInstruction)?.reference.let { it is MethodReference && it.name == "onDestroy" } }
            val player = (code[index] as ReferenceInstruction).reference as FieldReference
            val base = ((code[index + 1] as ReferenceInstruction).reference as MethodReference).definingClass
            check(mutableClassDefBy(base).methods.any { it.name == "pause" && it.parameterTypes.isEmpty() && it.returnType == "V" })
            val close = fragment.methods.single { it.name == "onDestroyView" && it.parameterTypes.isEmpty() }
            check(close.implementation!!.registerCount in 2..16)
            close.addInstructionsWithLabels(0, """
                iget-object v0, p0, $presenter
                if-eqz v0, :rt_clip_exit_done
                iget-object v0, v0, $player
                invoke-static {p0, v0}, Ltv/retwitch/mod/ClipExit;->onDestroyView(Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent(), ExternalLabel("rt_clip_exit_done", close.getInstruction(0)))
            println("[ReTwitch] clip viewer exit: ${presenter.type} -> ${player.type}")
            try {
                // A pager preloads adjacent clips. Resolve the specific page's IVS instance only when HD is tapped.
                val pause = mutableClassDefBy(base).methods.single { it.name == "pause" && it.parameterTypes.isEmpty() }
                val body = pause.instructions.toList()
                val nativePause = body.indices.single { i -> i > 0 && body[i].opcode == Opcode.INVOKE_INTERFACE &&
                        (body[i] as ReferenceInstruction).reference.let { it is MethodReference && it.name == "pause" } &&
                        body[i - 1].opcode == Opcode.IGET_OBJECT }
                val engine = (body[nativePause - 1] as ReferenceInstruction).reference as FieldReference
                val wrappers = mutableListOf<String>()
                classDefForEach { cls ->
                    if (engine.type in cls.interfaces && cls.fields.count { it.type == "Lcom/amazonaws/ivs/player/MediaPlayer;" } == 1 &&
                            cls.methods.any { m -> m.implementation?.instructions?.any {
                                ((it as? ReferenceInstruction)?.reference as? MethodReference)?.name == "loadClipManifest"
                            } == true }) wrappers += cls.type
                }
                val wrapper = mutableClassDefBy(wrappers.single())
                val ivs = wrapper.fields.single { it.type == "Lcom/amazonaws/ivs/player/MediaPlayer;" }
                val bind = fragment.methods.single { it.name == "onViewCreated" &&
                        it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/view/View;", "Landroid/os/Bundle;") }
                val bridge = ImmutableMethod(fragment.type, "retwitchClipPlayer", emptyList(), "Ljava/lang/Object;",
                    AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value, null, null, MutableMethodImplementation(3)).toMutable()
                bridge.addInstructions(0, """
                    iget-object v0, p0, $presenter
                    if-eqz v0, :no_player
                    iget-object v0, v0, $player
                    if-eqz v0, :no_player
                    iget-object v0, v0, $engine
                    instance-of v1, v0, ${wrapper.type}
                    if-eqz v1, :no_player
                    check-cast v0, ${wrapper.type}
                    iget-object v0, v0, $ivs
                    return-object v0
                    :no_player
                    const/4 v0, 0x0
                    return-object v0
                """.trimIndent())
                fragment.methods.add(bridge)
                bind.addInstructions(0, "invoke-static/range {p0 .. p1}, Ltv/retwitch/mod/ClipPlaybackQuality;->bind(Ljava/lang/Object;Landroid/view/View;)V")
                println("[ReTwitch] clip quality: bound to each viewer page")
            } catch (e: Exception) {
                println("[ReTwitch] clip page quality selector skipped: $e")
            }
        } catch (e: Exception) {
            println("[ReTwitch] clip viewer exit skipped: $e")
        }
    }
}
