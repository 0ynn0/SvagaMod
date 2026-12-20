package tv.retwitch.patches

import app.morphe.patcher.fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val PROBE = "Ltv/retwitch/mod/VodSeekProbe;"

val vodPresenterProbeFingerprint = fingerprint {
    strings("Should not be called from VodPlayerPresenter")
}

/** Diagnostic only: presenter intent, playlist reloads and the actual IVS seek in milliseconds. */
val retwitchVodSeekProbePatch = bytecodePatch(
    name = "ReTwitch VOD seek/reload diagnostics",
    description = "Logs VOD seeks and IVS source installs (logcat tag RTVodProbe). Diagnostic only.",
    default = false,
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch)

    execute {
        val presenter = vodPresenterProbeFingerprint.classDef
        val seek = presenter.methods.single {
            it.name == "seekTo" && it.returnType == "V" && it.parameterTypes.map(Any::toString) == listOf("I")
        }
        val executor = presenter.methods.single { method ->
            method.returnType == "V" && method.parameterTypes.size == 2 &&
                method.parameterTypes[0].toString() == "I" && method.instructions.any { ins ->
                    val ref = (ins as? ReferenceInstruction)?.reference as? MethodReference
                    ins.opcode == Opcode.INVOKE_SUPER && ref?.returnType == "V" &&
                        ref.parameterTypes.map(Any::toString) == method.parameterTypes.map(Any::toString)
                }
        }
        val trigger = mutableClassDefBy(executor.parameterTypes[1].toString())
        check(trigger.fields.map { it.name }.containsAll(listOf("SEEKBAR", "SEEK_MODAL", "UNSPECIFIED")))
        val reload = presenter.methods.single { method ->
            method.returnType == "V" && method.parameterTypes.map(Any::toString) == listOf("Ljava/lang/Integer;") &&
                method.instructions.any { ins ->
                    ((ins as? ReferenceInstruction)?.reference as? StringReference)?.string == "video_playlist_request"
                }
        }
        val engine = mutableClassDefBy("Lcom/amazonaws/ivs/player/CorePlayerImpl;")
        val engineSeek = engine.methods.single {
            it.name == "seekTo" && it.returnType == "V" && it.parameterTypes.map(Any::toString) == listOf("J")
        }
        val load = engine.methods.single {
            it.name == "load" && it.parameterTypes.map(Any::toString) == listOf("Lcom/amazonaws/ivs/player/MediaPlayer\$LoadOptions;")
        }
        seek.addInstructions(0, "invoke-static/range {p1 .. p1}, $PROBE->seekTo(I)V")
        executor.addInstructions(0, "invoke-static/range {p1 .. p2}, $PROBE->seekExec(ILjava/lang/Object;)V")
        reload.addInstructions(0, "invoke-static/range {p1 .. p1}, $PROBE->reload(Ljava/lang/Integer;)V")
        engineSeek.addInstructions(0, "invoke-static/range {p1 .. p2}, $PROBE->engineSeek(J)V")
        load.addInstructions(0, "invoke-static {}, $PROBE->engineSetSource()V")
    }
}
