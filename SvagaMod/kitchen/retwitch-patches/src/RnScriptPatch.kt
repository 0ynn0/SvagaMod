package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import app.morphe.patcher.patch.resourcePatch

private val rnScriptAssetPatch = resourcePatch {
    execute {
        val script = object {}.javaClass.classLoader.getResourceAsStream("retwitch-rn.js")!!.use { it.readBytes() }
        get("assets/retwitch-rn.js", false).apply { parentFile.mkdirs() }.writeBytes(script)
    }
}

/**
 * Native hooks don't reach React Native screens, so what changes them lives in our own script, which
 * `RnScript` evaluates right before Twitch's bundle (`ReactInstance.loadJSBundle`, not obfuscated).
 */
val retwitchRnScriptPatch = bytecodePatch(
    name = "ReTwitch RN script",
    description = "Runs the mod's script in React Native: compact Live tab, Live tab shelves.",
) {
    compatibleWith(twitchCompatibility)

    dependsOn(retwitchExtensionPatch, rnScriptAssetPatch)

    execute {
        try {
            mutableClassDefBy("Lcom/facebook/react/runtime/ReactInstance;").methods
                .single { it.name == "loadJSBundle" && it.parameterTypes.map(Any::toString) == listOf("Lcom/facebook/react/bridge/JSBundleLoader;") }
                .addInstructions(0, "invoke-static {p0}, Ltv/retwitch/mod/RnScript;->load(Ljava/lang/Object;)V")
        } catch (e: Exception) {
            println("[ReTwitch] RN script skipped: $e")
        }
        try {
            val host = mutableClassDefBy("Ltv/twitch/android/feature/discovery/feed/rn/bridge/TwitchRNChannelProfileHostModule;")
            if (host.methods.none { it.name == "dismissProfile" }) {
                val settings = host.methods.single { it.name == "openProfileSettings" && it.parameterTypes.isEmpty() }
                val fragmentHost = settings.instructions.mapNotNull { ins ->
                    ((ins as? ReferenceInstruction)?.reference as? MethodReference)?.takeIf {
                        ins.opcode == Opcode.INVOKE_DIRECT && it.definingClass == host.type && it.parameterTypes.isEmpty()
                    }
                }.single()
                val annotations = settings.annotations.filter { it.type == "Lcom/facebook/react/bridge/ReactMethod;" }.toSet()
                check(annotations.size == 1) { "missing ReactMethod annotation" }
                val method = ImmutableMethod(host.type, "dismissProfile", emptyList(), "V",
                    AccessFlags.PUBLIC.value or AccessFlags.FINAL.value, annotations, null,
                    MutableMethodImplementation(2)).toMutable()
                method.addInstructions(0, """
                    invoke-direct {p0}, ${host.type}->${fragmentHost.name}()${fragmentHost.returnType}
                    move-result-object v0
                    invoke-static {v0}, Ltv/retwitch/mod/RnScript;->dismissProfile(Landroid/app/Activity;)V
                    return-void
                """.trimIndent())
                host.methods.add(method)
                println("[ReTwitch] RN profile host: restored dismissProfile")
            }
        } catch (e: Exception) {
            println("[ReTwitch] RN profile back skipped: $e")
        }
    }
}
