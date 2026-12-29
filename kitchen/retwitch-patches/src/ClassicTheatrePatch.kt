package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val DECISION_KT = "Ltv/twitch/android/feature/discovery/feed/rn/theatre/RNTheatreRouteDecisionKt;"
private const val DECISION = "Ltv/twitch/android/feature/discovery/feed/rn/theatre/RNTheatreRouteDecision;"

/**
 * 31.x opens live channels in a React Native theatre (`TwitchIVSPlayerView`,
 * JS chat) that no native hook reaches: no third-party emotes or badges, no
 * player buttons, no usher proxy/VAFT. Every route into it asks
 * `RNTheatreRouteDecisionKt.rnTheatreRouteDecision(...)`; on any `Refuse*`
 * answer Twitch falls back to the native theatre. Every return of the decision
 * itself goes through `RnTheatreHook.route`, so a cold deep link cannot take an
 * unhooked call site. Class names are unobfuscated in 31.x.
 */
val retwitchClassicTheatrePatch = bytecodePatch(
    name = "ReTwitch classic theatre",
    description = "Opens channels in the native theatre instead of the React Native one, so ReTwitch chat and player features work there.",
) {
    compatibleWith(twitchCompatibility)

    dependsOn(retwitchExtensionPatch)

    execute {
        val method = mutableClassDefBy(DECISION_KT).methods.singleOrNull {
            it.name == "rnTheatreRouteDecision" && it.returnType == DECISION
        } ?: throw PatchException("rnTheatreRouteDecision not found")
        val insns = method.implementation?.instructions?.toList()
            ?: throw PatchException("rnTheatreRouteDecision has no implementation")
        val returns = insns.indices.filter { insns[it].opcode == Opcode.RETURN_OBJECT }
        if (returns.isEmpty()) throw PatchException("rnTheatreRouteDecision has no object returns")
        for (i in returns.sortedDescending()) {
            val reg = (insns[i] as OneRegisterInstruction).registerA
            method.replaceInstruction(
                i,
                "invoke-static {v$reg}, Ltv/retwitch/mod/RnTheatreHook;->route(Ljava/lang/Object;)Ljava/lang/Object;",
            )
            method.addInstructions(
                i + 1,
                """
                    move-result-object v$reg
                    check-cast v$reg, $DECISION
                    return-object v$reg
                """.trimIndent(),
            )
        }
        println("[ReTwitch] classic theatre: ${returns.size} return site(s) in $DECISION_KT")
    }
}
