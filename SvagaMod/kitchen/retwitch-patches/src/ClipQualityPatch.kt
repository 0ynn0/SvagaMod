package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

private const val CLIP_QUALITY = "Ltv/retwitch/mod/ClipPlaybackQuality;"

val retwitchClipQualityPatch = bytecodePatch(
    name = "ReTwitch clip playback quality",
    description = "Offers the renditions supplied for the current clip in its native player.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchClipExitPatch, retwitchPlayerTweaksPatch, retwitchRefreshStreamPatch)
    execute {
        val owners = mutableListOf<String>()
        classDefForEach { cls ->
            if (cls.fields.any { it.type == "Lcom/amazonaws/ivs/player/MediaPlayer;" } && cls.methods.any { m -> m.implementation?.instructions?.any {
                ((it as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                    ref.definingClass == "Lcom/amazonaws/ivs/player/MediaPlayer;" && ref.name == "loadClipManifest"
                } == true
            } == true }) owners += cls.type
        }
        var sites = 0
        for (owner in owners) for (method in mutableClassDefBy(owner).methods) {
            val code = method.implementation?.instructions?.toList() ?: continue
            fun ref(i: Int) = (code.getOrNull(i) as? ReferenceInstruction)?.reference as? MethodReference
            val load = code.indices.singleOrNull { ref(it)?.name == "loadClipManifest" } ?: continue
            val from = (0 until load).lastOrNull { ref(it)?.definingClass == "Ltv/twitch/android/models/clips/ClipQuality;" && ref(it)?.name == "fromString" } ?: continue
            // Stock fallback reads the original manifest from the clip source, before the optional experiment narrows its quality list.
            val fallback = load - 3
            if (fallback < from || code[fallback].opcode != Opcode.MOVE_OBJECT || code[fallback+1].opcode != Opcode.CHECK_CAST ||
                code[fallback+2].opcode != Opcode.IGET_OBJECT || ((code[fallback+2] as ReferenceInstruction).reference as? FieldReference)?.type != "Ljava/lang/String;") continue
            val init = (from-1 downTo 1).firstOrNull { code[it].opcode == Opcode.CONST_4 && code[it-1].opcode == Opcode.IF_EQZ } ?: continue
            val temp = (code[fallback] as TwoRegisterInstruction).registerA
            if (code[init+1].opcode != Opcode.IGET_OBJECT || (code[init+1] as TwoRegisterInstruction).registerA != temp
                    || (code[init] as OneRegisterInstruction).registerA == temp) continue
            method.addInstructionsWithLabels(init+1, """
                invoke-static {}, ${CLIP_QUALITY}->enabled()Z
                move-result v$temp
                if-nez v$temp, :rt_clip_all_qualities
            """.trimIndent(), ExternalLabel("rt_clip_all_qualities", code[fallback]))
            sites++
        }
        if (sites > 0) {
            val core = mutableClassDefBy("Lcom/amazonaws/ivs/player/CorePlayerImpl;")
            for (method in core.methods.filter { it.implementation != null && it.parameterTypes.isNotEmpty() }) {
                val clip = method.name == "loadClipManifest" && method.parameterTypes.first().toString() == "Ljava/lang/String;"
                val other = (method.name == "load" && method.parameterTypes.first().toString() == "Lcom/amazonaws/ivs/player/MediaPlayer\$LoadOptions;") ||
                    (method.name == "loadSource" && method.parameterTypes.first().toString() == "Lcom/amazonaws/ivs/player/Source;")
                if (clip || other) {
                    val hook = if (clip) "clipLoaded" else "otherLoaded"
                    method.addInstructions(0, "invoke-static/range {p0 .. p0}, ${CLIP_QUALITY}->${hook}(Ljava/lang/Object;)V")
                }
            }
        }
        println("[ReTwitch] clip quality: $sites native manifest loaders")
    }
}
