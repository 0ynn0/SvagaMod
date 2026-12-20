package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags

private val profileVideoType = fingerprint {
    parameters("Landroid/os/Bundle;")
    strings("highlights", "pastBroadcasts", "upload", "premieres")
    custom { method, _ -> AccessFlags.STATIC.isSet(method.accessFlags) && method.returnType.startsWith("L") }
}

/** The channel shelf writes VodContentType, but the channel list only reads the older boolean arguments (#144). */
val retwitchProfileVideoListFilterPatch = bytecodePatch(
    name = "ReTwitch channel video shelf filter",
    description = "Preserves the selected video shelf when opening View All on a channel.",
) {
    compatibleWith(twitchCompatibility)
    execute {
        try {
            val reader = profileVideoType.method
            check(reader.implementation!!.registerCount >= 3)
            val type = reader.returnType
            reader.addInstructionsWithLabels(0, """
                const-string v0, "VodContentType"
                invoke-virtual {p0, v0}, Landroid/os/Bundle;->getSerializable(Ljava/lang/String;)Ljava/io/Serializable;
                move-result-object v0
                instance-of v1, v0, $type
                if-eqz v1, :rt_previous_video_arguments
                check-cast v0, $type
                return-object v0
            """.trimIndent(), ExternalLabel("rt_previous_video_arguments", reader.getInstruction(0)))
            println("[ReTwitch] channel video shelf filter: ${reader.definingClass}->${reader.name}")
        } catch (e: Exception) {
            println("[ReTwitch] channel video shelf filter skipped: $e")
        }
    }
}
