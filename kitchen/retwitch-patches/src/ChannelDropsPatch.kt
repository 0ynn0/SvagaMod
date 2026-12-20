package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.w3c.dom.Element

private val channelDropsResources = resourcePatch {
    dependsOn(retwitchExtensionPatch)
    execute {
        document("res/layout/chat_settings_bottom_sheet.xml").use { doc ->
            val titles = doc.getElementsByTagName("TextView")
            val first = (0 until titles.length).map { titles.item(it) as Element }
                .single { it.getAttribute("android:id") == "@id/channel_mode_title" }
            val row = doc.createElement("tv.retwitch.mod.ChannelDrops")
            row.setAttribute("android:id", "@+id/rt_channel_drops")
            row.setAttribute("android:layout_width", "0dp")
            row.setAttribute("android:layout_height", "wrap_content")
            row.setAttribute("app:layout_constraintStart_toStartOf", "parent")
            row.setAttribute("app:layout_constraintEnd_toEndOf", "parent")
            row.setAttribute("app:layout_constraintTop_toBottomOf", first.getAttribute("app:layout_constraintTop_toBottomOf"))
            first.parentNode.insertBefore(row, first)
            first.setAttribute("app:layout_constraintTop_toBottomOf", "@id/rt_channel_drops")
        }
    }
}

val retwitchChannelDropsPatch = bytecodePatch(
    name = "ReTwitch channel Drops",
    description = "Adds channel Drops and their progress to the chat settings sheet.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(channelDropsResources)
    execute {
        val fragment = mutableClassDefBy("Ltv/twitch/android/shared/chat/settings/entry/ChatSettingsFragment;")
        val method = fragment.methods.single { it.name == "onCreateView" && it.returnType == "Landroid/view/View;" }
        val index = method.instructions.indexOfLast { it.opcode == Opcode.RETURN_OBJECT }
        check(index >= 0)
        val view = (method.instructions.elementAt(index) as OneRegisterInstruction).registerA
        method.addInstructions(index, """
            invoke-static/range {v$view .. v$view}, Ltv/retwitch/mod/ChannelDrops;->wrap(Landroid/view/View;)Landroid/view/View;
            move-result-object v$view
        """.trimIndent())
    }
}
