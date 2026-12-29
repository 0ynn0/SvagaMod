package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private val theatreBackgroundAudio = fingerprint {
    returns("V")
    custom { method, _ ->
        method.parameterTypes.isEmpty() && method.implementation?.instructions?.any {
            it.getReference<MethodReference>()?.toString() == "Lcom/comscore/Analytics;->notifyExitForeground()V"
        } == true
    }
}

val retwitchPipBackgroundAudioPatch = bytecodePatch(
    name = "ReTwitch PiP background audio",
    description = "Use the viewer's background audio setting when the screen turns off in PiP.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch)

    execute {
        // 31.9.0 jb40.I0: after isFinishing and the playback eligibility flag, M (set by
        // onPictureInPictureModeChanged) skips the native background audio request altogether.
        val method = theatreBackgroundAudio.method
        val code = method.instructions.toList()
        val finishing = code.indexOfFirst {
            it.getReference<MethodReference>()?.toString() == "Landroid/app/Activity;->isFinishing()Z"
        }
        require(finishing > 0 && code[finishing - 1].opcode == Opcode.IGET_OBJECT)
        val activity = code[finishing - 1].getReference<FieldReference>()!!
        val branch = finishing + 6
        require(code.slice(finishing + 1..branch).map { it.opcode } == listOf(
            Opcode.MOVE_RESULT, Opcode.IF_NEZ, Opcode.IGET_BOOLEAN, Opcode.IF_EQZ, Opcode.IGET_BOOLEAN, Opcode.IF_NEZ
        ))
        val flag = (code[branch] as OneRegisterInstruction).registerA
        require((code[branch - 1] as OneRegisterInstruction).registerA == flag)

        // Reuse the flag register only for this branch. Leave the actual PiP state intact on wake.
        method.addInstructionsWithLabels(branch, """
            if-eqz v$flag, :original
            iget-object v$flag, p0, $activity
            invoke-static {v$flag}, Ltv/retwitch/mod/PipGuard;->blocksBackgroundAudio(Landroid/app/Activity;)Z
            move-result v$flag
        """.trimIndent(), ExternalLabel("original", method.getInstruction(branch)))
        println("[ReTwitch] PiP background audio: ${method.definingClass}->${method.name}")
    }
}
