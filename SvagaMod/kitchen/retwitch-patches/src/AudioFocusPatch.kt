package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/** Follow the native focus request to its listener; other SDKs' focus listeners stay untouched. */
val retwitchAudioFocusPatch = bytecodePatch(
    name = "ReTwitch keep video playing on audio focus loss",
    description = "Optionally suppresses Twitch's automatic pause when another app takes audio focus.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch)
    execute {
        try {
            val owners = mutableListOf<String>()
            classDefForEach { c ->
                if (c.instanceFields.count { it.type == "Landroid/media/AudioFocusRequest;" } != 1) return@classDefForEach
                val ctor = c.methods.singleOrNull { it.name == "<init>" &&
                    it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/media/AudioManager;") }
                    ?: return@classDefForEach
                if (ctor.implementation?.instructions?.any {
                        val call = (it as? ReferenceInstruction)?.reference as? MethodReference
                        call?.definingClass == "Landroid/media/AudioFocusRequest\$Builder;" && call.name == "setOnAudioFocusChangeListener"
                    } == true) owners += c.type
            }
            val owner = owners.single()
            val listeners = mutableListOf<String>()
            classDefForEach { c ->
                if ("Landroid/media/AudioManager\$OnAudioFocusChangeListener;" in c.interfaces &&
                    c.instanceFields.any { it.type == owner } && c.methods.any {
                        it.name == "onAudioFocusChange" && it.parameterTypes.map(CharSequence::toString) == listOf("I")
                    }) listeners += c.type
            }
            val listener = listeners.single()
            val method = mutableClassDefBy(listener).methods.single { it.name == "onAudioFocusChange" }
            check(method.implementation!!.registerCount > 2) { "No free focus callback local" }
            method.addInstructionsWithLabels(0, """
                invoke-static/range {p1 .. p1}, Ltv/retwitch/mod/AudioFocusPolicy;->ignoreLoss(I)Z
                move-result v0
                if-eqz v0, :rt_native_focus
                return-void
            """.trimIndent(), ExternalLabel("rt_native_focus", method.getInstruction(0)))
            println("[ReTwitch] native audio focus: $owner -> $listener")
        } catch (e: Exception) {
            println("[ReTwitch] native audio focus skipped: $e")
        }
    }
}
